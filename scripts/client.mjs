// What the load test and the crash test share: a small client for a SteadyHook server running in Docker.

const SERVER = process.env.STEADYHOOK_URL ?? 'http://localhost:8080'
const BATCH_SIZE = 1000
const BATCHES_AT_ONCE = 4

export async function call(method, path, body) {
  const headers = { 'Content-Type': 'application/json' }
  if (process.env.STEADYHOOK_API_KEY) headers.Authorization = `Bearer ${process.env.STEADYHOOK_API_KEY}`
  const response = await fetch(`${SERVER}/api${path}`, { method, headers, body: JSON.stringify(body) })
  if (!response.ok) throw new Error(`${method} ${path} returned ${response.status}: ${await response.text()}`)
  return response.json()
}

export async function sendEvents(count) {
  const sizes = []
  for (let left = count; left > 0; left -= BATCH_SIZE) sizes.push(Math.min(left, BATCH_SIZE))
  async function sendUntilEmpty() {
    while (sizes.length > 0) await call('POST', '/events/batch', { events: createEvents(sizes.pop()) })
  }
  await Promise.all(Array.from({ length: BATCHES_AT_ONCE }, sendUntilEmpty))
}

function createEvents(count) {
  return Array.from({ length: count }, (_, number) => ({
    type: 'pickup.booked',
    data: { pickupId: `pickup_${number}`, householdSize: 3, slot: '10:00' },
  }))
}

export async function waitUntilFinished() {
  while (true) {
    const { totals } = await call('GET', '/overview')
    if (totals.waiting + totals.sending === 0) return totals
    await sleep(250)
  }
}

/** Messages that reached the practice apps, and how many of them arrived more than once. */
export async function countReceived() {
  const apps = Object.values(await call('GET', '/demo/receiver'))
  return {
    received: apps.reduce((sum, app) => sum + app.received, 0),
    repeats: apps.reduce((sum, app) => sum + app.repeats, 0),
  }
}

export const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))
export const format = (number) => Math.round(number).toLocaleString('en-US')
