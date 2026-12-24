const HEIGHT = 18
const STEP = 4
const BAR = 3
const BASE = 17
const LOWEST = 3

/** A figure over a few weeks, one bar per day, small enough for a cell of a table. */
export function Sparkline({ label, values }: Readonly<{ label: string; values: readonly number[] }>) {
  const width = values.length * STEP
  const highest = Math.max(...values, 1)

  return (
    <svg
      role='img'
      aria-label={label}
      width={width}
      height={HEIGHT}
      viewBox={`0 0 ${String(width)} ${String(HEIGHT)}`}
      className='align-middle'
    >
      <path d={`M0 ${String(BASE + 0.5)}h${String(width)}`} className='stroke-border' />
      {values.map((value, index) => {
        const height = Math.max(LOWEST, (value / highest) * BASE)
        const left = index * STEP

        return value === 0 ? null : <rect key={left} x={left} y={BASE - height} width={BAR} height={height} className='fill-series' />
      })}
    </svg>
  )
}
