import { useCallback, useState } from 'react'
import type { Api } from '../api/api'
import type { Delivery, DeliveryStatus } from '../api/types'
import { formatTime } from '../format'
import { usePolling } from '../usePolling'
import { DeliveryDialog } from './DeliveryDialog'
import { STATUS_DETAILS } from './statusDetails'

const REFRESH_MS = 2000
const PAGE_SIZE = 25
const FILTERS: { label: string; status?: DeliveryStatus }[] = [
  { label: 'All' },
  { label: 'Waiting', status: 'WAITING' },
  { label: 'Delivered', status: 'DELIVERED' },
  { label: 'Failed', status: 'FAILED' },
]

interface DeliveriesProps {
  api: Api
  failedCount: number
  perform: (action: () => Promise<unknown>) => Promise<void>
}

export function Deliveries({ api, failedCount, perform }: DeliveriesProps) {
  const [status, setStatus] = useState<DeliveryStatus>()
  /** The last ID of each page before this one. Empty on the first page. */
  const [previousPages, setPreviousPages] = useState<number[]>([])
  const [openId, setOpenId] = useState<number>()
  const before = previousPages.at(-1)
  const load = useCallback(() => api.deliveries(status, before), [api, status, before])
  const { data: deliveries = [], refresh } = usePolling(load, REFRESH_MS)

  function filterBy(newStatus?: DeliveryStatus) {
    setStatus(newStatus)
    setPreviousPages([])
  }

  async function act(action: () => Promise<unknown>) {
    await perform(action)
    await refresh()
  }

  return (
    <section className="panel" aria-labelledby="deliveries-heading">
      <div className="panel-heading">
        <div>
          <h2 id="deliveries-heading">Deliveries</h2>
          <p>Open one to see what was sent and how each attempt went.</p>
        </div>
        {failedCount > 0 && (
          <button className="button" onClick={() => act(api.retryAllFailed)}>Send all failed again</button>
        )}
      </div>
      <div className="filters" role="group" aria-label="Filter deliveries">
        {FILTERS.map((filter) => (
          <button key={filter.label} aria-pressed={filter.status === status} onClick={() => filterBy(filter.status)}>
            {filter.label}
          </button>
        ))}
      </div>
      {deliveries.length === 0 ? (
        <p className="empty">{status ? 'None right now.' : 'Nothing yet. Send some events to see them here.'}</p>
      ) : (
        <DeliveryTable deliveries={deliveries} onOpen={setOpenId} />
      )}
      {(previousPages.length > 0 || deliveries.length === PAGE_SIZE) && (
        <div className="pages">
          <button className="button" disabled={previousPages.length === 0}
            onClick={() => setPreviousPages(previousPages.slice(0, -1))}>Newer</button>
          <button className="button" disabled={deliveries.length < PAGE_SIZE}
            onClick={() => setPreviousPages([...previousPages, deliveries.at(-1)!.id])}>Older</button>
        </div>
      )}
      {openId !== undefined && (
        <DeliveryDialog api={api} id={openId} onClose={() => setOpenId(undefined)} act={act} />
      )}
    </section>
  )
}

function DeliveryTable({ deliveries, onOpen }: { deliveries: Delivery[]; onOpen: (id: number) => void }) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            <th scope="col">Event</th>
            <th scope="col">Status</th>
            <th scope="col">Endpoint</th>
            <th scope="col" className="number">Attempts</th>
            <th scope="col">Accepted</th>
          </tr>
        </thead>
        <tbody>
          {deliveries.map((delivery) => {
            const { label, Icon } = STATUS_DETAILS[delivery.status]
            return (
              <tr key={delivery.id}>
                <td>
                  <button className="link-button" onClick={() => onOpen(delivery.id)}>
                    {delivery.eventType} <span className="muted">#{delivery.id}</span>
                  </button>
                </td>
                <td>
                  <span className={`status status-${delivery.status.toLowerCase()}`}><Icon aria-hidden /> {label}</span>
                </td>
                <td>{delivery.endpointName}</td>
                <td className="number">{delivery.attempts}</td>
                <td>{formatTime(delivery.createdAt)}</td>
              </tr>
            )
          })}
        </tbody>
      </table>
    </div>
  )
}
