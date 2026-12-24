import { dayX, linePath, yOf } from '../lib/frame.helpers'
import type { PlotFrame } from '../types/chart.types'

interface DayLinesProps {
  frame: PlotFrame
  values: readonly number[]
  /** The same days of the period before; empty when it is not known. */
  previous: readonly number[]
}

/** The period in a line over the one before. Its last stretch is dotted: the day is still running. */
export function DayLines({ frame, values, previous }: Readonly<DayLinesProps>) {
  const pointsOf = (series: readonly number[]) =>
    series.map((value, index) => [dayX(frame, index, series.length), yOf(frame, value)] as const)

  const points = pointsOf(values)

  return (
    <g fill='none' strokeLinejoin='round'>
      {previous.length > 0 && <path d={linePath(pointsOf(previous))} className='stroke-series-past' strokeWidth={1.5} opacity={0.75} />}
      <path d={linePath(points.slice(0, -1))} className='stroke-series' strokeWidth={2} />
      <path d={linePath(points.slice(-2))} className='stroke-series' strokeWidth={2} strokeDasharray='3 4' />
    </g>
  )
}
