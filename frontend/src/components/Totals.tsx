import type { DeliveryCounts, DeliveryStatus } from '../api/types'
import { formatCount } from '../format'
import { STATUS_DETAILS } from './statusDetails'

const ORDER: DeliveryStatus[] = ['DELIVERED', 'SENDING', 'WAITING', 'FAILED']

export function Totals({ totals }: { totals: DeliveryCounts }) {
  const countOf = (status: DeliveryStatus) => totals[status.toLowerCase() as keyof DeliveryCounts]
  const all = ORDER.reduce((sum, status) => sum + countOf(status), 0)

  return (
    <div className="totals">
      <dl className="tiles">
        {ORDER.map((status) => {
          const { label, Icon } = STATUS_DETAILS[status]
          return (
            <div key={status} className="tile">
              <dt className={`status status-${status.toLowerCase()}`}>
                <Icon aria-hidden /> {label}
              </dt>
              <dd>{formatCount(countOf(status))}</dd>
            </div>
          )
        })}
      </dl>
      <div className="progress" aria-hidden>
        {ORDER.filter((status) => countOf(status) > 0).map((status) => (
          <span key={status} className={`fill-${status.toLowerCase()}`} style={{ flexGrow: countOf(status) / all }} />
        ))}
      </div>
    </div>
  )
}
