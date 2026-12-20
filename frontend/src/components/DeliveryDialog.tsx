import { useCallback } from 'react'
import type { Api } from '../api/api'
import type { Attempt } from '../api/types'
import { formatCount, formatTime } from '../format'
import { usePolling } from '../usePolling'
import { Dialog } from './Dialog'
import { STATUS_DETAILS } from './statusDetails'

const REFRESH_MS = 1000

interface DeliveryDialogProps {
  api: Api
  id: number
  onClose: () => void
  act: (action: () => Promise<unknown>) => Promise<void>
}

export function DeliveryDialog({ api, id, onClose, act }: DeliveryDialogProps) {
  const load = useCallback(() => api.delivery(id), [api, id])
  const { data, error, refresh } = usePolling(load, REFRESH_MS)

  async function sendAgain() {
    await act(() => api.retry(id))
    await refresh()
  }

  if (!data) {
    return <Dialog title={`Delivery #${id}`} onClose={onClose}><p>{error ? error.message : 'Loading…'}</p></Dialog>
  }

  const { delivery, payload, history } = data
  const { label, Icon } = STATUS_DETAILS[delivery.status]
  return (
    <Dialog title={`Delivery #${id}`} onClose={onClose}>
      <p>
        <span className={`status status-${delivery.status.toLowerCase()}`}><Icon aria-hidden /> {label}</span>{' '}
        {delivery.eventType} to {delivery.endpointName}
      </p>
      {delivery.status === 'WAITING' && history.length > 0 && (
        <p className="muted">Due for another try at {formatTime(delivery.nextAttemptAt)}, or when the app recovers.</p>
      )}
      {delivery.status === 'FAILED' && (
        <button className="button button-main" onClick={sendAgain}>Send again</button>
      )}
      <h3>Attempts</h3>
      {history.length === 0 ? <p className="muted">Not sent yet.</p> : (
        <ol className="attempts">
          {history.map((attempt, index) => <AttemptRow key={index} attempt={attempt} />)}
        </ol>
      )}
      <h3>Data</h3>
      <pre>{JSON.stringify(payload, null, 2)}</pre>
    </Dialog>
  )
}

function AttemptRow({ attempt }: { attempt: Attempt }) {
  const succeeded = attempt.statusCode !== null && attempt.statusCode >= 200 && attempt.statusCode < 300
  const { Icon } = STATUS_DETAILS[succeeded ? 'DELIVERED' : 'FAILED']
  return (
    <li>
      <span className={`status status-${succeeded ? 'delivered' : 'failed'}`}>
        <Icon aria-hidden /> {attempt.statusCode === null ? 'No reply' : `Replied ${attempt.statusCode}`}
      </span>
      <span className="muted">{formatTime(attempt.attemptedAt)}, took {formatCount(attempt.durationMs)} ms</span>
      {(attempt.error || attempt.responseBody) && <code>{attempt.error ?? attempt.responseBody}</code>}
    </li>
  )
}
