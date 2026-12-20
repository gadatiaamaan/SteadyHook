// Measures how fast SteadyHook accepts and delivers events. Start it first with "docker compose up -d --build".
//   node scripts/load-test.mjs

import { call, countReceived, format, sendEvents, sleep, waitUntilFinished } from './client.mjs'

const BURST_EVENTS = 20_000
const STEADY_EVENTS_PER_SECOND = 100
const STEADY_SECONDS = 15
const SAMPLE_PAGES = 40

await waitUntilFinished()
await warmUp()
await measureBurst()
await measureSteadyTraffic()

/** Java runs slowly until it has compiled the busy parts of the code, so the first events don't count. */
async function warmUp() {
  await sendEvents(5_000)
  await waitUntilFinished()
}

async function measureBurst() {
  const before = await countReceived()
  const startedAt = Date.now()
  await sendEvents(BURST_EVENTS)
  const acceptSeconds = (Date.now() - startedAt) / 1000
  await waitUntilFinished()
  const totalSeconds = (Date.now() - startedAt) / 1000
  const after = await countReceived()
  const delivered = after.received - before.received

  console.log(`Burst: ${format(BURST_EVENTS)} events at once, each going to 2 apps`)
  console.log(`  Accepted   ${format(BURST_EVENTS / acceptSeconds)} events per second`)
  console.log(`  Delivered  ${format(delivered / totalSeconds)} messages per second`)
  console.log(`  Arrived    ${format(delivered)} of ${format(BURST_EVENTS * 2)}, with ${after.repeats - before.repeats} repeats`)
}

async function measureSteadyTraffic() {
  for (let second = 0; second < STEADY_SECONDS; second++) {
    const nextSecond = sleep(1000)
    await Promise.all(Array.from({ length: STEADY_EVENTS_PER_SECOND }, (_, number) => sendOneSpreadOut(number)))
    await nextSecond
  }
  await waitUntilFinished()
  const times = await sampleDeliveryTimes()

  console.log(`Steady: ${STEADY_EVENTS_PER_SECOND} events per second for ${STEADY_SECONDS} seconds`)
  console.log(`  Half arrived within       ${percentile(times, 0.5)} ms`)
  console.log(`  95 of 100 arrived within  ${percentile(times, 0.95)} ms`)
  console.log(`  99 of 100 arrived within  ${percentile(times, 0.99)} ms`)
}

async function sendOneSpreadOut(number) {
  await sleep((number / STEADY_EVENTS_PER_SECOND) * 1000)
  await call('POST', '/events', { type: 'pickup.booked', data: { number } })
}

/** The time from accepting each of the newest events to delivering it, shortest first. */
async function sampleDeliveryTimes() {
  const times = []
  let before = ''
  for (let page = 0; page < SAMPLE_PAGES; page++) {
    const deliveries = await call('GET', `/deliveries?status=DELIVERED${before}`)
    times.push(...deliveries.map(({ createdAt, completedAt }) => new Date(completedAt) - new Date(createdAt)))
    before = `&before=${deliveries.at(-1).id}`
  }
  return times.sort((a, b) => a - b)
}

function percentile(sorted, share) {
  return sorted[Math.floor(sorted.length * share)]
}
