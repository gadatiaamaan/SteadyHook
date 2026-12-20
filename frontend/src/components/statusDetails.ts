import { CircleCheck, CircleX, Clock, Pause, Power, Send, type LucideIcon } from 'lucide-react'
import type { DeliveryStatus, EndpointHealth } from '../api/types'

interface Details {
  label: string
  Icon: LucideIcon
}

export const STATUS_DETAILS: Record<DeliveryStatus, Details> = {
  DELIVERED: { label: 'Delivered', Icon: CircleCheck },
  SENDING: { label: 'Sending', Icon: Send },
  WAITING: { label: 'Waiting', Icon: Clock },
  FAILED: { label: 'Failed', Icon: CircleX },
}

export const HEALTH_DETAILS: Record<EndpointHealth, Details> = {
  HEALTHY: { label: 'Healthy', Icon: CircleCheck },
  PAUSED: { label: 'Paused', Icon: Pause },
  OFF: { label: 'Off', Icon: Power },
}
