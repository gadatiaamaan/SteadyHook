import type { Api } from '../api/api'
import { createBrokenEvent, createSampleEvent } from '../api/sampleEvents'
import { Simulation } from './simulation'

const TICK_MS = 100
/** After the computer sleeps, skip the gap instead of simulating hours at once. */
const LONGEST_CATCH_UP_MS = 60_000

/** Runs the dashboard on a simulation inside the browser. Reloading the page starts over. */
export function createDemoApi(): Api {
  let clock = Date.now()
  let lastTick = clock
  let eventsSent = 0
  const simulation = new Simulation(clock)

  setInterval(() => {
    const now = Date.now()
    clock += Math.min(now - lastTick, LONGEST_CATCH_UP_MS)
    lastTick = now
    simulation.advanceTo(clock)
  }, TICK_MS)

  return {
    overview: async () => simulation.overview(),
    deliveries: async (status, before) => simulation.findDeliveries(status, before),

    async delivery(id) {
      const details = simulation.findDelivery(id)
      if (!details) throw new Error('Delivery not found')
      return details
    },

    async sendEvents(count) {
      for (let index = 0; index < count; index++) simulation.accept(createSampleEvent(eventsSent++))
    },

    sendBrokenEvent: async () => simulation.accept(createBrokenEvent()),

    async addEndpoint(endpoint) {
      simulation.addEndpoint(endpoint)
      return createSecret()
    },

    setEndpointEnabled: async (id, enabled) => simulation.setEndpointEnabled(id, enabled),
    deleteEndpoint: async (id) => simulation.deleteEndpoint(id),
    retry: async (id) => simulation.retry(id),
    retryAllFailed: async () => simulation.retryAllFailed(),
    receiver: async () => simulation.receiverStatus(),
    setReceiverMode: async (app, mode) => simulation.setReceiverMode(app, mode),
  }
}

function createSecret(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(32))
  return `whsec_${btoa(String.fromCharCode(...bytes))}`
}
