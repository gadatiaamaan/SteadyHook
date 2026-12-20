/** These match the JSON from the server. */

export type DeliveryStatus = 'WAITING' | 'SENDING' | 'DELIVERED' | 'FAILED'
export type EndpointHealth = 'HEALTHY' | 'PAUSED' | 'OFF'

export interface Endpoint {
  id: number
  name: string
  url: string
  eventTypes: string[]
  health: EndpointHealth
  pausedUntil: string | null
  createdAt: string
}

export interface NewEndpoint {
  name: string
  url: string
  eventTypes: string[]
}

export interface DeliveryCounts {
  waiting: number
  sending: number
  delivered: number
  failed: number
}

export interface EndpointOverview {
  endpoint: Endpoint
  counts: DeliveryCounts
}

export interface Overview {
  totals: DeliveryCounts
  endpoints: EndpointOverview[]
  /** The last 60 full seconds, oldest first. */
  deliveredPerSecond: number[]
}

export interface Delivery {
  id: number
  eventId: number
  eventType: string
  endpointId: number
  endpointName: string
  status: DeliveryStatus
  attempts: number
  createdAt: string
  nextAttemptAt: string
  completedAt: string | null
}

export interface Attempt {
  statusCode: number | null
  error: string | null
  responseBody: string | null
  durationMs: number
  attemptedAt: string
}

export interface DeliveryDetails {
  delivery: Delivery
  payload: unknown
  history: Attempt[]
}

export type ReceiverApp = 'reminders' | 'schedule'
export type ReceiverMode = 'WORKING' | 'DOWN' | 'SLOW'

/** The practice apps that can be broken on purpose. */
export type ReceiverStatus = Record<ReceiverApp, { mode: ReceiverMode; received: number; repeats: number }>
