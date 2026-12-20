// Kills part of the system while it is delivering, then checks that every message still arrived.
// Start SteadyHook first with "docker compose up -d --build".
//   node scripts/crash-test.mjs            kills one of the two servers
//   node scripts/crash-test.mjs kafka      kills Kafka, and starts it again after 5 seconds

import { execSync } from 'node:child_process'
import { countReceived, format, sendEvents, sleep, waitUntilFinished } from './client.mjs'

const EVENTS = 10_000
const EXPECTED = EVENTS * 2
const KAFKA_OUTAGE_MS = 5_000
const victim = process.argv[2] === 'kafka' ? 'kafka' : 'server-2'

await waitUntilFinished()
const before = await countReceived()
await sendEvents(EVENTS)

const atCrash = (await countReceived()).received - before.received
// "kill" ends the process instantly. It gets no chance to finish its work or clean up.
docker(`kill ${victim}`)
console.log(`Killed ${victim} after ${format(atCrash)} of ${format(EXPECTED)} messages had arrived`)

if (victim === 'kafka') {
  await sleep(KAFKA_OUTAGE_MS)
  docker('up -d --no-build kafka')
}
// When a server is killed, the other one has to finish the work alone.
await waitUntilFinished()
docker('up -d --no-build server-2')

const after = await countReceived()
const arrived = after.received - before.received
console.log(`Arrived:  ${format(arrived)}`)
console.log(`Missing:  ${format(EXPECTED - arrived)}`)
console.log(`Repeated: ${format(after.repeats - before.repeats)} (the receiver can tell by the message ID)`)

if (atCrash >= EXPECTED) {
  console.error('Everything had arrived before the crash, so this run proved nothing.')
  process.exit(1)
}
process.exit(arrived === EXPECTED ? 0 : 1)

function docker(command) {
  execSync(`docker compose ${command}`, { stdio: 'ignore' })
}
