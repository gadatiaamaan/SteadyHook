import { describe, expect, it } from 'vitest'
import { createBrokenEvent, createSampleEvent } from '../src/api/sampleEvents'
import { RULES, retryDelay } from '../src/demo/rules'
import { Simulation } from '../src/demo/simulation'

const SECOND = 1000

/** A simulation with a clock the test controls and the same "random" numbers every time. */
function start() {
  let time = 1_000_000
  let seed = 1
  const random = () => (seed = (seed * 16807) % 2147483647) / 2147483647
  const simulation = new Simulation(time, random)
  return {
    simulation,
    send: (count: number) => {
      for (let number = 0; number < count; number++) simulation.accept(createSampleEvent(number))
    },
    wait: (ms: number) => simulation.advanceTo((time += ms)),
    endpoint: (name: string) => simulation.overview().endpoints.find(({ endpoint }) => endpoint.name === name)!,
  }
}

describe('retryDelay', () => {
  it('doubles up to the maximum and loses at most half', () => {
    expect(retryDelay(1, 1)).toBe(1 * SECOND)
    expect(retryDelay(3, 1)).toBe(4 * SECOND)
    expect(retryDelay(20, 1)).toBe(RULES.maxDelayMs)
    expect(retryDelay(1, 0)).toBe(SECOND / 2)
  })
})

describe('Simulation', () => {
  it('delivers every event to every endpoint', () => {
    const { simulation, send, wait } = start()
    send(10_000)
    wait(60 * SECOND)

    expect(simulation.overview().totals).toEqual({ waiting: 0, sending: 0, delivered: 20_000, failed: 0 })
    expect(simulation.receiverStatus().reminders.received).toBe(10_000)
  })

  it('never has too many requests in progress', () => {
    const { send, wait, endpoint } = start()
    send(1_000)
    for (let step = 0; step < 50; step++) {
      wait(50)
      expect(endpoint('Text reminders').counts.sending).toBeLessThanOrEqual(RULES.maxInProgressPerEndpoint)
    }
  })

  it('pauses a broken app, keeps the other one going, and catches up after the fix', () => {
    const { simulation, send, wait, endpoint } = start()
    simulation.setReceiverMode('reminders', 'DOWN')
    send(5_000)
    wait(30 * SECOND)

    expect(endpoint('Text reminders').endpoint.health).toBe('PAUSED')
    expect(endpoint('Text reminders').counts.delivered).toBe(0)
    expect(endpoint('Volunteer schedule').counts.delivered).toBe(5_000)

    simulation.setReceiverMode('reminders', 'WORKING')
    wait(40 * SECOND)

    expect(endpoint('Text reminders').endpoint.health).toBe('HEALTHY')
    expect(endpoint('Text reminders').counts.delivered).toBe(5_000)
  })

  it('sends only one request at a time to check on a paused app', () => {
    const { simulation, send, wait, endpoint } = start()
    simulation.setReceiverMode('reminders', 'DOWN')
    send(1_000)
    wait(2 * SECOND)
    for (let step = 0; step < 200; step++) {
      wait(50)
      expect(endpoint('Text reminders').counts.sending).toBeLessThanOrEqual(1)
    }
  })

  it('gives up on a rejected event without pausing the app, and can send it again', () => {
    const { simulation, wait, endpoint } = start()
    simulation.accept(createBrokenEvent())
    wait(60 * SECOND)

    expect(endpoint('Text reminders').counts.failed).toBe(1)
    expect(endpoint('Text reminders').endpoint.health).toBe('HEALTHY')
    const [failed] = simulation.findDeliveries('FAILED')
    expect(simulation.findDelivery(failed.id)!.history).toHaveLength(RULES.maxAttempts)

    simulation.retry(failed.id)
    expect(simulation.findDelivery(failed.id)!.delivery.status).toBe('WAITING')
  })

  it('gives up on an app that never answers', () => {
    const { simulation, send, wait } = start()
    simulation.setReceiverMode('schedule', 'SLOW')
    send(1)
    wait(RULES.requestTimeoutMs + SECOND)

    const delivery = simulation.findDeliveries().find(({ endpointName }) => endpointName === 'Volunteer schedule')!
    const [attempt] = simulation.findDelivery(delivery.id)!.history
    expect(attempt.statusCode).toBeNull()
    expect(attempt.error).toContain('within 5 seconds')
  })

  it('respects event types and switched-off endpoints', () => {
    const { simulation, send, endpoint } = start()
    simulation.addEndpoint({ name: 'Home delivery', url: 'https://home.example', eventTypes: ['pickup.cancelled'] })
    simulation.setEndpointEnabled(endpoint('Volunteer schedule').endpoint.id, false)
    send(4)

    expect(endpoint('Home delivery').counts.waiting).toBe(1)
    expect(endpoint('Text reminders').counts.waiting).toBe(4)
    expect(endpoint('Volunteer schedule').counts.waiting).toBe(0)
  })

  it('forgets an endpoint that is deleted while requests are on their way', () => {
    const { simulation, send, wait, endpoint } = start()
    send(50)
    wait(50)
    simulation.deleteEndpoint(endpoint('Text reminders').endpoint.id)
    wait(10 * SECOND)

    expect(simulation.overview().totals.delivered).toBe(50)
  })

  it('lists deliveries newest first, one page at a time', () => {
    const { simulation, send } = start()
    send(20)
    const firstPage = simulation.findDeliveries()
    const secondPage = simulation.findDeliveries(undefined, firstPage.at(-1)!.id)

    expect(firstPage).toHaveLength(25)
    expect(secondPage).toHaveLength(15)
    expect(secondPage[0].id).toBeLessThan(firstPage.at(-1)!.id)
  })
})
