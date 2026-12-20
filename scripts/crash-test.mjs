// Kills one of the two servers while it is delivering, then checks that every message still arrived.
// Start SteadyHook first with "docker compose up -d --build".
//   node scripts/crash-test.mjs

import { execSync } from 'node:child_process'
import { countReceived, format, sendEvents, sleep, waitUntilFinished } from './client.mjs'

const EVENTS = 20_000
const EXPECTED = EVENTS * 2

const before = await countReceived()
await sendEvents(EVENTS)
await sleep(1000)

const atCrash = (await countReceived()).received - before.received
// "kill" ends the process instantly. It gets no chance to finish its work or clean up.
docker('kill server-2')
console.log(`Killed server 2 after ${format(atCrash)} of ${format(EXPECTED)} messages had arrived`)

const totals = await waitUntilFinished()
docker('up -d --no-build server-2')
const after = await countReceived()
const arrived = after.received - before.received

console.log(`Arrived:  ${format(arrived)}`)
console.log(`Missing:  ${format(EXPECTED - arrived)}`)
console.log(`Repeated: ${format(after.repeats - before.repeats)} (the receiver can tell by the message ID)`)
console.log(`Failed:   ${format(totals.failed)}`)
if (atCrash === EXPECTED) {
  console.error('Everything had arrived before the crash, so this run proved nothing.')
  process.exit(1)
}
process.exit(arrived === EXPECTED ? 0 : 1)

function docker(command) {
  execSync(`docker compose ${command}`, { stdio: 'ignore' })
}
