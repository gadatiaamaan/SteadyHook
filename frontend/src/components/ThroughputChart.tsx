import { useState, type PointerEvent } from 'react'
import { formatCount } from '../format'

const WIDTH = 1000
const HEIGHT = 180

/** Deliveries per second over the last minute. */
export function ThroughputChart({ perSecond }: { perSecond: number[] }) {
  const [hovered, setHovered] = useState<number>()
  const highest = roundUp(Math.max(...perSecond))
  const lastIndex = perSecond.length - 1
  const x = (index: number) => (index / lastIndex) * WIDTH
  const y = (count: number) => HEIGHT - (count / highest) * HEIGHT
  const line = perSecond.map((count, index) => `${index === 0 ? 'M' : 'L'}${x(index)},${y(count)}`).join('')

  function followPointer(event: PointerEvent<HTMLDivElement>) {
    const { left, width } = event.currentTarget.getBoundingClientRect()
    const index = Math.round(((event.clientX - left) / width) * lastIndex)
    setHovered(Math.min(Math.max(index, 0), lastIndex))
  }

  return (
    <figure className="chart">
      <figcaption>Delivered per second, over the last minute</figcaption>
      <div className="chart-body">
        <div className="chart-scale" aria-hidden>
          <span>{formatCount(highest)}</span>
          <span>{formatCount(highest / 2)}</span>
          <span>0</span>
        </div>
        <div className="chart-plot" onPointerMove={followPointer} onPointerLeave={() => setHovered(undefined)}>
          <svg viewBox={`0 0 ${WIDTH} ${HEIGHT}`} preserveAspectRatio="none" role="img"
            aria-label={`The latest is ${formatCount(perSecond[lastIndex])} deliveries per second.`}>
            <path className="chart-grid" d={`M0,0H${WIDTH}M0,${HEIGHT / 2}H${WIDTH}`} />
            <path className="chart-area" d={`${line}L${WIDTH},${HEIGHT}L0,${HEIGHT}Z`} />
            <path className="chart-line" d={line} />
            <path className="chart-baseline" d={`M0,${HEIGHT}H${WIDTH}`} />
          </svg>
          {hovered !== undefined && (
            <>
              <span className="chart-crosshair" style={{ left: `${(hovered / lastIndex) * 100}%` }} />
              <span className="chart-dot" style={{
                left: `${(hovered / lastIndex) * 100}%`,
                top: `${(1 - perSecond[hovered] / highest) * 100}%`,
              }} />
              <span className={`chart-tooltip ${hovered > lastIndex / 2 ? 'chart-tooltip-left' : ''}`}
                style={{ left: `${(hovered / lastIndex) * 100}%` }}>
                <strong>{formatCount(perSecond[hovered])}</strong> {describeAge(lastIndex - hovered + 1)}
              </span>
            </>
          )}
        </div>
        <div className="chart-times" aria-hidden>
          <span>1 minute ago</span>
          <span>Now</span>
        </div>
      </div>
      <details>
        <summary>Show as a table</summary>
        <div className="table-scroll chart-table">
          <table>
            <thead>
              <tr><th scope="col">When</th><th scope="col" className="number">Delivered</th></tr>
            </thead>
            <tbody>
              {perSecond.map((count, index) => (
                <tr key={index}>
                  <td>{describeAge(lastIndex - index + 1)}</td>
                  <td className="number">{formatCount(count)}</td>
                </tr>
              )).reverse()}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  )
}

function describeAge(seconds: number): string {
  return seconds === 1 ? '1 second ago' : `${seconds} seconds ago`
}

/** The next tidy number (such as 100, 200, 500, or 1,000) for the top of the scale. */
function roundUp(value: number): number {
  if (value <= 10) return 10
  const magnitude = 10 ** Math.floor(Math.log10(value))
  return [1, 2, 5, 10].map((step) => step * magnitude).find((candidate) => candidate >= value)!
}
