import { t } from '@lingui/core/macro'
import { useMediaQuery } from '@/hooks/use-media-query'
import { addDays, formatDay, formatLongDay } from '@/lib/dates/dates.formatters'
import { formatCount, formatDuration } from '@/lib/format/numbers.formatters'
import { useChartCursor } from '../hooks/use-chart-cursor'
import { useElementSize } from '../hooks/use-element-size'
import { axisTicks, formatTick, labelledDays } from '../lib/axis.helpers'
import { dayX, plotFrame, yOf } from '../lib/frame.helpers'
import type { ChartUnit } from '../types/chart.types'
import { ChartAxis } from './chart-axis'
import { ChartTooltip } from './chart-tooltip'
import { DayBars } from './day-bars'
import { DayLines } from './day-lines'

export type DayChartForm = 'bars' | 'lines'

interface DayChartProps {
  label: string
  /** The day of the first value, such as `2026-12-24`. The last value is today's. */
  from: string
  values: readonly number[]
  previous: readonly number[]
  /** Before this day the server kept nothing, which is not a zero. */
  trackedSince: string | null
  form: DayChartForm
  unit: ChartUnit
  height?: number | undefined
}

const HEIGHT = 286
const HIGHEST_ON_PHONE = 220
const EDGE_LABEL = 22

/** A figure day by day, in bars, or in a line over the period before. The arrows of the keyboard read it day by day. */
export function DayChart({ label, from, values, previous, trackedSince, form, unit, height: wanted = HEIGHT }: Readonly<DayChartProps>) {
  const { ref, width } = useElementSize<HTMLDivElement>()
  const isPhone = useMediaQuery('(width < 680px)')

  const height = isPhone ? Math.min(wanted, HIGHEST_ON_PHONE) : wanted
  const past = form === 'lines' ? previous : []
  const ticks = axisTicks(Math.max(...values, ...past), unit).map((value) => ({ value, label: formatTick(value, unit) }))
  const frame = plotFrame({ width, height, tickLabels: ticks.map((tick) => tick.label), highest: ticks.at(-1)?.value ?? 1 })
  const xOf = (index: number) => dayX(frame, index, values.length)

  const { cursor, handlers } = useChartCursor(values.length, xOf)
  const format = unit === 'duration' ? formatDuration : formatCount
  const middle = frame.top + frame.plotHeight / 2
  const isKept = (index: number) => trackedSince !== null && addDays(from, index) >= trackedSince

  const linesAt = (index: number) => {
    const isToday = index === values.length - 1
    const date = formatLongDay(addDays(from, index))
    const day = isToday ? t`${date}, still going` : date
    const now = { label: day, value: isKept(index) ? format(values[index] ?? 0) : t`Not recorded` }
    const before = previous[index]

    return before === undefined ? [now] : [now, { label: formatLongDay(addDays(from, index - values.length)), value: format(before) }]
  }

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
        {cursor !== null && (
          <rect
            x={xOf(cursor.index) - frame.plotWidth / values.length / 2}
            y={frame.top}
            width={frame.plotWidth / values.length}
            height={frame.plotHeight}
            className='fill-accent'
          />
        )}
        {values.every((value) => value === 0) && (
          <text x={frame.left + frame.plotWidth / 2} y={middle} textAnchor='middle' className='fill-muted-foreground'>
            {isKept(values.length - 1) ? t`Nothing over the period` : t`Not recorded yet`}
          </text>
        )}
        {form === 'bars' ? <DayBars frame={frame} values={values} /> : <DayLines frame={frame} values={values} previous={previous} />}
        {form === 'lines' && cursor !== null && (
          <circle
            cx={xOf(cursor.index)}
            cy={yOf(frame, values[cursor.index] ?? 0)}
            r={4}
            strokeWidth={2}
            className='fill-series stroke-background'
          />
        )}
        {labelledDays(values.length, frame.plotWidth).map((index) => (
          <text
            key={index}
            x={Math.min(xOf(index), width - EDGE_LABEL)}
            y={height - 4}
            textAnchor='middle'
            className='fill-muted-foreground'
          >
            {xOf(index) < frame.left + EDGE_LABEL ? '' : formatDay(addDays(from, index))}
          </text>
        ))}
      </svg>
      {cursor !== null && <ChartTooltip left={cursor.left} top={cursor.top} lines={linesAt(cursor.index)} />}
    </div>
  )
}
