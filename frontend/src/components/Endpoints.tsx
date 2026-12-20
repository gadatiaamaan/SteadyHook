import { Plus } from 'lucide-react'
import { useState } from 'react'
import type { Api } from '../api/api'
import type { EndpointOverview, ReceiverApp, ReceiverMode, ReceiverStatus } from '../api/types'
import { formatCount } from '../format'
import { AddEndpoint } from './AddEndpoint'
import { HEALTH_DETAILS } from './statusDetails'

const MODE_LABELS: Record<ReceiverMode, string> = {
  WORKING: 'Working',
  DOWN: 'Down',
  SLOW: 'Never answers',
}

interface EndpointsProps {
  api: Api
  endpoints: EndpointOverview[]
  receiver: ReceiverStatus | null
  perform: (action: () => Promise<unknown>) => Promise<void>
}

export function Endpoints({ api, endpoints, receiver, perform }: EndpointsProps) {
  const [isAdding, setIsAdding] = useState(false)

  return (
    <section className="panel" aria-labelledby="endpoints-heading">
      <div className="panel-heading">
        <div>
          <h2 id="endpoints-heading">Endpoints</h2>
          <p>The apps that receive events. Each has its own queue, so one broken app can't hold up another.</p>
        </div>
        <button className="button" onClick={() => setIsAdding(true)}>
          <Plus aria-hidden /> Add endpoint
        </button>
      </div>
      {endpoints.length === 0 && <p className="empty">No endpoints yet. Add one to start receiving events.</p>}
      <ul className="endpoints">
        {endpoints.map((row) => (
          <EndpointCard key={row.endpoint.id} {...row} api={api} receiver={receiver} perform={perform} />
        ))}
      </ul>
      {isAdding && <AddEndpoint api={api} onClose={() => setIsAdding(false)} perform={perform} />}
    </section>
  )
}

type EndpointCardProps = EndpointOverview & Omit<EndpointsProps, 'endpoints'>

function EndpointCard({ endpoint, counts, api, receiver, perform }: EndpointCardProps) {
  const { label, Icon } = HEALTH_DETAILS[endpoint.health]
  const isOff = endpoint.health === 'OFF'
  const app = practiceAppFor(endpoint.url)

  function confirmDelete() {
    if (window.confirm(`Delete ${endpoint.name} and its delivery history?`)) {
      perform(() => api.deleteEndpoint(endpoint.id))
    }
  }

  return (
    <li className="endpoint">
      <div className="endpoint-title">
        <h3>{endpoint.name}</h3>
        <span className={`status status-${endpoint.health.toLowerCase()}`}>
          <Icon aria-hidden /> {label}
        </span>
      </div>
      <p className="endpoint-url">{endpoint.url}</p>
      <dl className="endpoint-counts">
        <div><dt>Delivered</dt><dd>{formatCount(counts.delivered)}</dd></div>
        <div><dt>Waiting</dt><dd>{formatCount(counts.waiting + counts.sending)}</dd></div>
        <div><dt>Failed</dt><dd>{formatCount(counts.failed)}</dd></div>
      </dl>
      <div className="endpoint-actions">
        {receiver && app && (
          <label>
            This app is{' '}
            <select value={receiver[app].mode}
              onChange={(event) => perform(() => api.setReceiverMode(app, event.target.value as ReceiverMode))}>
              {Object.entries(MODE_LABELS).map(([mode, text]) => <option key={mode} value={mode}>{text}</option>)}
            </select>
          </label>
        )}
        <button className="link-button" onClick={() => perform(() => api.setEndpointEnabled(endpoint.id, isOff))}>
          {isOff ? 'Turn on' : 'Turn off'}
        </button>
        <button className="link-button" onClick={confirmDelete}>Delete</button>
      </div>
    </li>
  )
}

/** The practice apps have fixed addresses, in the demo and in docker-compose.yml. */
function practiceAppFor(url: string): ReceiverApp | null {
  if (url === 'https://reminders.example/webhooks' || url === 'http://receiver:9000/reminders') return 'reminders'
  if (url === 'https://schedule.example/webhooks' || url === 'http://receiver:9000/schedule') return 'schedule'
  return null
}
