import { t } from '@lingui/core/macro'
import { ChartAxis } from '@/components/chart/ui/chart-axis'
import { ChartTooltip } from '@/components/chart/ui/chart-tooltip'
import { useChartCursor } from '@/components/chart/hooks/use-chart-cursor'
import { useElementSize } from '@/components/chart/hooks/use-element-size'
import { linePath, plotFrame, yOf } from '@/components/chart/lib/frame.helpers'
import { formatShare } from '@/lib/format/numbers.formatters'

interface ShareCurveProps {
  label: string
  /** Shares between 0 and 1, one per day, from day 0. */
  shares: readonly number[]
  /** What the tooltip calls a day, such as « 7 days after signing up ». */
  nameDay: (day: number) => string
  height?: number | undefined
}

const HEIGHT = 250
const RIGHT_ROOM = 6
const SHARES = [0, 0.25, 0.5, 0.75, 1]
const NAMED_DAYS = [0, 7, 14, 21, 30, 45, 60]

/** The share still there as days pass. */
export function ShareCurve({ label, shares, nameDay, height = HEIGHT }: Readonly<ShareCurveProps>) {
  const { ref, width } = useElementSize<HTMLDivElement>()
  const ticks = SHARES.map((value) => ({ value, label: formatShare(value) }))
  const frame = plotFrame({ width, height, tickLabels: ticks.map((tick) => tick.label), highest: 1 })
  const last = Math.max(1, shares.length - 1)
  const xOf = (day: number) => frame.left + (day * (frame.plotWidth - RIGHT_ROOM)) / last

  const { cursor, handlers } = useChartCursor(shares.length, xOf)
  const anchorOf = (day: number) => (day === last ? 'end' : 'middle')

  return (
    <div ref={ref}>
      <svg
        role='img'
        aria-label={label}
        tabIndex={0}
        viewBox={`0 0 ${String(width)} ${String(height)}`}
        className='block w-full touch-pan-y overflow-visible text-[13px]'
        style={{ height }}
        {...handlers}
      >
        <ChartAxis frame={frame} ticks={ticks} />
        <path
          d={linePath(shares.map((share, day) => [xOf(day), yOf(frame, share)] as const))}
          fill='none'
          strokeWidth={2}
          strokeLinejoin='round'
          className='stroke-series'
        />
        {NAMED_DAYS.filter((day) => day <= last).map((day) => (
          <text key={day} x={xOf(day)} y={height - 4} textAnchor={day === 0 ? 'start' : anchorOf(day)} className='fill-muted-foreground'>
            {t`D${day}`}
          </text>
        ))}
        {cursor !== null && (
          <>
            <line
              x1={xOf(cursor.index)}
              x2={xOf(cursor.index)}
              y1={frame.top}
              y2={frame.top + frame.plotHeight}
              opacity={0.5}
              className='stroke-muted-foreground'
            />
            <circle
              cx={xOf(cursor.index)}
              cy={yOf(frame, shares[cursor.index] ?? 0)}
              r={4}
              strokeWidth={2}
              className='fill-series stroke-background'
            />
          </>
        )}
      </svg>
      {cursor !== null && (
        <ChartTooltip
          left={cursor.left}
          top={cursor.top}
          lines={[{ label: nameDay(cursor.index), value: formatShare(shares[cursor.index] ?? 0) }]}
        />
      )}
    </div>
  )
}
