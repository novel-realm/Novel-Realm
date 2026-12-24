import { yOf } from '../lib/frame.helpers'
import type { PlotFrame } from '../types/chart.types'

interface ChartAxisProps {
  frame: PlotFrame
  ticks: readonly { value: number; label: string }[]
}

/** The horizontal lines of a chart and what each is worth. */
export function ChartAxis({ frame, ticks }: Readonly<ChartAxisProps>) {
  return ticks.map(({ value, label }) => {
    const line = Math.round(yOf(frame, value)) + 0.5

    return (
      <g key={value}>
        <line x1={frame.left} x2={frame.width} y1={line} y2={line} className={value === 0 ? 'stroke-border' : 'stroke-grid'} />
        <text x={0} y={yOf(frame, value) + 4.5} className='fill-muted-foreground'>
          {label}
        </text>
      </g>
    )
  })
}
