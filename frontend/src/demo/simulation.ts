import type { SampleEvent } from '../api/sampleEvents'
import type {
  Attempt,
  Delivery,
  DeliveryCounts,
  DeliveryDetails,
  DeliveryStatus,
  EndpointOverview,
  NewEndpoint,
  Overview,
  ReceiverApp,
  ReceiverMode,
  ReceiverStatus,
} from '../api/types'
import { receiverIsStruggling, retryDelay, RULES } from './rules'
import { TimeQueue } from './timeQueue'

const STEP_MS = 50
const CHART_SECONDS = 60
const PAGE_SIZE = 25
const FASTEST_REPLY_MS = 120
const SLOWEST_REPLY_MS = 320

interface SimulatedEndpoint {
  id: number
  name: string
  url: string
  eventTypes: string[]
  createdAt: number
  app: ReceiverApp | null
  enabled: boolean
  consecutiveFailures: number
  pausedUntil: number
  counts: DeliveryCounts
  waiting: TimeQueue<SimulatedDelivery>
}

interface SimulatedDelivery {
  id: number
  eventId: number
  event: SampleEvent
  endpoint: SimulatedEndpoint
  status: DeliveryStatus
  attempts: number
  createdAt: number
  nextAttemptAt: number
  completedAt: number | null
  history: Attempt[]
}

interface Reply {
  afterMs: number
  statusCode: number | null
  body: string | null
  error: string | null
}

/**
 * Plays out what the server does, without a server. It follows the same rules for limits, retries, and pausing.
 * Replies come from pretend apps, and time only moves when advanceTo is called, so tests can run it instantly.
 */
export class Simulation {
  private endpoints: SimulatedEndpoint[] = []
  private deliveries: SimulatedDelivery[] = []
  private readonly byId = new Map<number, SimulatedDelivery>()
  private readonly inProgress = new TimeQueue<SimulatedDelivery>()
  private readonly pendingReplies = new Map<number, Reply>()
  private readonly deliveredBySecond = new Map<number, number>()
  private readonly apps: ReceiverStatus = {
    reminders: { mode: 'WORKING', received: 0, repeats: 0 },
    schedule: { mode: 'WORKING', received: 0, repeats: 0 },
  }
  private readonly random: () => number
  private now: number
  private lastId = 0

  constructor(startTime: number, random: () => number = Math.random) {
    this.now = startTime
    this.random = random
    this.addEndpoint({ name: 'Text reminders', url: 'https://reminders.example/webhooks', eventTypes: ['*'] }, 'reminders')
    this.addEndpoint({ name: 'Volunteer schedule', url: 'https://schedule.example/webhooks', eventTypes: ['*'] }, 'schedule')
  }

  advanceTo(time: number) {
    while (this.now + STEP_MS <= time) {
      this.now += STEP_MS
      this.handleReplies()
      this.endpoints.forEach((endpoint) => this.sendDue(endpoint))
    }
  }

  // ── Actions ──────────────────────────────────────────────────────────────

  addEndpoint(endpoint: NewEndpoint, app: ReceiverApp | null = null) {
    this.endpoints.push({
      ...endpoint,
      id: ++this.lastId,
      createdAt: this.now,
      app,
      enabled: true,
      consecutiveFailures: 0,
      pausedUntil: 0,
      counts: { waiting: 0, sending: 0, delivered: 0, failed: 0 },
      waiting: new TimeQueue(),
    })
  }

  setEndpointEnabled(id: number, enabled: boolean) {
    const endpoint = this.endpoints.find((candidate) => candidate.id === id)
    if (!endpoint) return
    endpoint.enabled = enabled
    endpoint.consecutiveFailures = 0
    endpoint.pausedUntil = 0
  }

  deleteEndpoint(id: number) {
    this.endpoints = this.endpoints.filter((endpoint) => endpoint.id !== id)
    this.deliveries = this.deliveries.filter((delivery) => {
      if (delivery.endpoint.id !== id) return true
      this.byId.delete(delivery.id)
      return false
    })
  }

  accept(event: SampleEvent) {
    const eventId = ++this.lastId
    for (const endpoint of this.endpoints) {
      const wantsEvent = endpoint.eventTypes.includes('*') || endpoint.eventTypes.includes(event.type)
      if (endpoint.enabled && wantsEvent) this.createDelivery(eventId, event, endpoint)
    }
  }

  retry(id: number) {
    const delivery = this.byId.get(id)
    if (delivery?.status !== 'FAILED') return
    delivery.attempts = 0
    delivery.completedAt = null
    this.wait(delivery, 0)
  }

  retryAllFailed() {
    this.deliveries.filter((delivery) => delivery.status === 'FAILED').forEach((delivery) => this.retry(delivery.id))
  }

  setReceiverMode(app: ReceiverApp, mode: ReceiverMode) {
    this.apps[app].mode = mode
  }

  // ── Delivering ───────────────────────────────────────────────────────────

  private createDelivery(eventId: number, event: SampleEvent, endpoint: SimulatedEndpoint) {
    const delivery: SimulatedDelivery = {
      id: ++this.lastId,
      eventId,
      event,
      endpoint,
      status: 'WAITING',
      attempts: 0,
      createdAt: this.now,
      nextAttemptAt: this.now,
      completedAt: null,
      history: [],
    }
    endpoint.counts.waiting++
    this.deliveries.push(delivery)
    this.byId.set(delivery.id, delivery)
    endpoint.waiting.add(this.now, delivery)
  }

  private sendDue(endpoint: SimulatedEndpoint) {
    if (!endpoint.enabled || endpoint.pausedUntil > this.now) return
    // After a pause, a single delivery goes out to check whether the receiver is back.
    const checkingForRecovery = endpoint.consecutiveFailures >= RULES.pauseAfterFailures
    const limit = checkingForRecovery ? 1 : RULES.maxInProgressPerEndpoint
    while (endpoint.counts.sending < limit) {
      const delivery = endpoint.waiting.takeDue(this.now)
      if (!delivery) return
      this.send(delivery)
    }
  }

  private send(delivery: SimulatedDelivery) {
    this.setStatus(delivery, 'SENDING')
    const reply = this.decideReply(delivery)
    this.pendingReplies.set(delivery.id, reply)
    this.inProgress.add(this.now + reply.afterMs, delivery)
  }

  private decideReply({ endpoint, event }: SimulatedDelivery): Reply {
    const mode = endpoint.app ? this.apps[endpoint.app].mode : 'WORKING'
    const afterMs = Math.round(FASTEST_REPLY_MS + this.random() * (SLOWEST_REPLY_MS - FASTEST_REPLY_MS))
    if (mode === 'SLOW') {
      const error = `No complete response within ${RULES.requestTimeoutMs / 1000} seconds`
      return { afterMs: RULES.requestTimeoutMs, statusCode: null, body: null, error }
    }
    if (mode === 'DOWN') return { afterMs, statusCode: 503, body: '{"error":"This app is down"}', error: null }
    if (event.data.broken) {
      return { afterMs, statusCode: 400, body: '{"error":"This event makes no sense"}', error: null }
    }
    return { afterMs, statusCode: 200, body: '{"repeat":false}', error: null }
  }

  private handleReplies() {
    let delivery = this.inProgress.takeDue(this.now)
    while (delivery) {
      const reply = this.pendingReplies.get(delivery.id)!
      this.pendingReplies.delete(delivery.id)
      // The endpoint may have been deleted while this was on its way.
      if (this.byId.has(delivery.id)) this.handleReply(delivery, reply)
      delivery = this.inProgress.takeDue(this.now)
    }
  }

  private handleReply(delivery: SimulatedDelivery, reply: Reply) {
    delivery.attempts++
    delivery.history.push({
      statusCode: reply.statusCode,
      error: reply.error,
      responseBody: reply.body,
      durationMs: reply.afterMs,
      attemptedAt: toIso(this.now),
    })
    this.updateHealth(delivery.endpoint, reply.statusCode)

    if (reply.statusCode === 200) {
      this.finish(delivery, 'DELIVERED')
      this.countDelivered(delivery.endpoint)
    } else if (delivery.attempts < RULES.maxAttempts) {
      this.wait(delivery, retryDelay(delivery.attempts, this.random()))
    } else {
      this.finish(delivery, 'FAILED')
    }
  }

  private updateHealth(endpoint: SimulatedEndpoint, statusCode: number | null) {
    if (!receiverIsStruggling(statusCode)) {
      endpoint.consecutiveFailures = 0
      endpoint.pausedUntil = 0
      return
    }
    endpoint.consecutiveFailures++
    if (endpoint.consecutiveFailures >= RULES.pauseAfterFailures) endpoint.pausedUntil = this.now + RULES.pauseMs
  }

  private wait(delivery: SimulatedDelivery, delayMs: number) {
    this.setStatus(delivery, 'WAITING')
    delivery.nextAttemptAt = this.now + delayMs
    delivery.endpoint.waiting.add(delivery.nextAttemptAt, delivery)
  }

  private finish(delivery: SimulatedDelivery, status: 'DELIVERED' | 'FAILED') {
    this.setStatus(delivery, status)
    delivery.completedAt = this.now
  }

  private countDelivered(endpoint: SimulatedEndpoint) {
    const second = Math.floor(this.now / 1000)
    this.deliveredBySecond.set(second, (this.deliveredBySecond.get(second) ?? 0) + 1)
    this.deliveredBySecond.delete(second - CHART_SECONDS - 1)
    if (endpoint.app) this.apps[endpoint.app].received++
  }

  private setStatus(delivery: SimulatedDelivery, status: DeliveryStatus) {
    const counts = delivery.endpoint.counts
    counts[countName(delivery.status)]--
    counts[countName(status)]++
    delivery.status = status
  }

  // ── What the dashboard shows ─────────────────────────────────────────────

  overview(): Overview {
    const totals: DeliveryCounts = { waiting: 0, sending: 0, delivered: 0, failed: 0 }
    for (const { counts } of this.endpoints) {
      totals.waiting += counts.waiting
      totals.sending += counts.sending
      totals.delivered += counts.delivered
      totals.failed += counts.failed
    }
    const thisSecond = Math.floor(this.now / 1000)
    const deliveredPerSecond = Array.from(
      { length: CHART_SECONDS },
      (_, index) => this.deliveredBySecond.get(thisSecond - CHART_SECONDS + index) ?? 0,
    )
    return { totals, endpoints: this.endpoints.map(toEndpointOverview), deliveredPerSecond }
  }

  findDeliveries(status?: DeliveryStatus, before = Infinity): Delivery[] {
    const found: Delivery[] = []
    for (let index = this.deliveries.length - 1; index >= 0 && found.length < PAGE_SIZE; index--) {
      const delivery = this.deliveries[index]
      if (delivery.id < before && (!status || delivery.status === status)) found.push(toDelivery(delivery))
    }
    return found
  }

  findDelivery(id: number): DeliveryDetails | undefined {
    const delivery = this.byId.get(id)
    return delivery && { delivery: toDelivery(delivery), payload: delivery.event.data, history: [...delivery.history] }
  }

  receiverStatus(): ReceiverStatus {
    return structuredClone(this.apps)
  }
}

function countName(status: DeliveryStatus): keyof DeliveryCounts {
  return status.toLowerCase() as keyof DeliveryCounts
}

function toIso(time: number): string {
  return new Date(time).toISOString()
}

function toEndpointOverview(endpoint: SimulatedEndpoint): EndpointOverview {
  const isPaused = endpoint.consecutiveFailures >= RULES.pauseAfterFailures
  return {
    endpoint: {
      id: endpoint.id,
      name: endpoint.name,
      url: endpoint.url,
      eventTypes: endpoint.eventTypes,
      health: !endpoint.enabled ? 'OFF' : isPaused ? 'PAUSED' : 'HEALTHY',
      pausedUntil: endpoint.pausedUntil ? toIso(endpoint.pausedUntil) : null,
      createdAt: toIso(endpoint.createdAt),
    },
    counts: { ...endpoint.counts },
  }
}

function toDelivery(delivery: SimulatedDelivery): Delivery {
  return {
    id: delivery.id,
    eventId: delivery.eventId,
    eventType: delivery.event.type,
    endpointId: delivery.endpoint.id,
    endpointName: delivery.endpoint.name,
    status: delivery.status,
    attempts: delivery.attempts,
    createdAt: toIso(delivery.createdAt),
    nextAttemptAt: toIso(delivery.nextAttemptAt),
    completedAt: delivery.completedAt === null ? null : toIso(delivery.completedAt),
  }
}
