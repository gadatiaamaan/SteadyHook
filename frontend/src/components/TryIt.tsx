import { FileWarning, Plug, Send, Unplug } from 'lucide-react'
import { useState } from 'react'
import type { Api } from '../api/api'
import type { EndpointOverview, Overview, ReceiverStatus } from '../api/types'
import { formatCount } from '../format'

const EVENT_COUNT = 10_000
/** Enough to watch, without slowing down the visitor's browser. */
const MOST_WAITING = 60_000

interface TryItProps {
  api: Api
  overview: Overview
  receiver: ReceiverStatus
  isDemo: boolean
  perform: (action: () => Promise<unknown>) => Promise<void>
}

export function TryIt({ api, overview, receiver, isDemo, perform }: TryItProps) {
  const [isSending, setIsSending] = useState(false)
  const isBroken = receiver.reminders.mode !== 'WORKING'

  async function sendEvents() {
    setIsSending(true)
    await perform(() => api.sendEvents(EVENT_COUNT))
    setIsSending(false)
  }

  return (
    <section className="panel try-it" aria-labelledby="try-heading">
      <h2 id="try-heading">Try it</h2>
      <p>
        Picture a food bank. When a family books a pickup, one app texts them a reminder and another plans the
        volunteers. Send some bookings, then break the reminder app while they are being delivered.
      </p>
      <div className="actions">
        <button className="button button-main" onClick={sendEvents}
          disabled={isSending || overview.totals.waiting > MOST_WAITING}>
          <Send aria-hidden /> {isSending ? 'Sending…' : `Send ${formatCount(EVENT_COUNT)} events`}
        </button>
        <button className="button"
          onClick={() => perform(() => api.setReceiverMode('reminders', isBroken ? 'WORKING' : 'DOWN'))}>
          {isBroken ? <Plug aria-hidden /> : <Unplug aria-hidden />}
          {isBroken ? 'Fix text reminders' : 'Break text reminders'}
        </button>
        <button className="button" onClick={() => perform(api.sendBrokenEvent)}>
          <FileWarning aria-hidden /> Send one bad event
        </button>
      </div>
      <p className="narration" aria-live="polite">
        {describeSituation(overview, isBroken, isDemo)}
      </p>
    </section>
  )
}

/** Says in plain words what the numbers below are showing. */
function describeSituation({ totals, endpoints }: Overview, isBroken: boolean, isDemo: boolean): string {
  const paused = endpoints.find(({ endpoint }) => endpoint.health === 'PAUSED')
  if (paused) return describePaused(paused, isBroken)

  const unfinished = totals.waiting + totals.sending
  if (unfinished > 0) {
    return `Delivering now, with ${formatCount(unfinished)} to go. ${isBroken ? '' : 'Try breaking text reminders.'}`
  }
  if (totals.failed > 0) {
    return `Failed after every attempt: ${formatCount(totals.failed)}. Nothing is thrown away. You can open it below and send it again.`
  }
  if (totals.delivered > 0) return `All ${formatCount(totals.delivered)} deliveries arrived. Nothing was lost.`
  return isDemo ? 'Each event goes to both apps, so 10,000 events become 20,000 deliveries.' : 'Ready when you are.'
}

function describePaused({ endpoint, counts }: EndpointOverview, isBroken: boolean): string {
  const held = formatCount(counts.waiting + counts.sending)
  return isBroken
    ? `${endpoint.name} is down, so sending to it is paused. ${held} messages are safe and waiting. Other apps aren't affected. Fix it whenever you like.`
    : `${endpoint.name} has just been fixed. The next check will notice, and ${held} waiting messages will follow.`
}
