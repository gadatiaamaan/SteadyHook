/** Made-up events from a food bank's booking system, where families book a time to pick up groceries. */
const EVENT_TYPES = ['pickup.booked', 'pickup.confirmed', 'pickup.moved', 'pickup.cancelled']

export interface SampleEvent {
  type: string
  data: Record<string, unknown>
}

export function createSampleEvent(number: number): SampleEvent {
  return {
    type: EVENT_TYPES[number % EVENT_TYPES.length],
    data: { pickupId: `pickup_${1000 + number}`, householdSize: 1 + ((number * 7) % 6), slot: `${9 + (number % 8)}:00` },
  }
}

export function createBrokenEvent(): SampleEvent {
  return { type: 'pickup.booked', data: { pickupId: null, broken: true } }
}
