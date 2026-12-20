import type {
  Delivery,
  DeliveryDetails,
  DeliveryStatus,
  NewEndpoint,
  Overview,
  ReceiverApp,
  ReceiverMode,
  ReceiverStatus,
} from './types'

/** Everything the dashboard can do. One version talks to the server, and the other runs in the browser. */
export interface Api {
  overview(): Promise<Overview>
  /** The newest 25 deliveries, or the 25 before the given ID. */
  deliveries(status?: DeliveryStatus, before?: number): Promise<Delivery[]>
  delivery(id: number): Promise<DeliveryDetails>
  sendEvents(count: number): Promise<void>
  /** Sends one event that the practice apps always reject. */
  sendBrokenEvent(): Promise<void>
  /** Returns the signing secret, which can't be seen again. */
  addEndpoint(endpoint: NewEndpoint): Promise<string>
  setEndpointEnabled(id: number, enabled: boolean): Promise<void>
  deleteEndpoint(id: number): Promise<void>
  retry(deliveryId: number): Promise<void>
  retryAllFailed(): Promise<void>
  /** Null when the server isn't running with its practice apps. */
  receiver(): Promise<ReceiverStatus | null>
  setReceiverMode(app: ReceiverApp, mode: ReceiverMode): Promise<void>
}
