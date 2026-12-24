import { t } from '@lingui/core/macro'
import { FigureStrip } from '@/components/figure-strip/ui/figure-strip'
import type { ChartUnit } from '@/components/chart/types/chart.types'
import { formatDay } from '@/lib/dates/dates.formatters'
import { formatCount, formatDuration } from '@/lib/format/numbers.formatters'
import type { Metric, MetricItem } from '../types/metric.types'
import { Change } from './change'

interface MetricStripProps {
  items: readonly MetricItem[]
  selected: string
  onSelect: (id: string) => void
  /** Writes a total its own way, such as « 12 readers »; the unit of the figure otherwise. */
  formatTotal?: ((total: number) => string) | undefined
}

const formatUnit = (value: number, unit: ChartUnit) => (unit === 'duration' ? formatDuration(value) : formatCount(value))

function Comparison({ metric, unit }: Readonly<{ metric: Metric; unit: ChartUnit }>) {
  if (metric.previousTotal !== null) {
    const before = formatUnit(metric.previousTotal, unit)

    return (
      <>
        <Change total={metric.total} previous={metric.previousTotal} /> {t`from ${before}`}
      </>
    )
  }

  if (metric.trackedSince === null) return t`No data`

  const day = formatDay(metric.trackedSince)

  return t`Since ${day}`
}

/** The key figures of a page beside the period before. The chosen one is drawn by `MetricChart`. */
export function MetricStrip({ items, selected, onSelect, formatTotal }: Readonly<MetricStripProps>) {
  return (
    <FigureStrip
      figures={items.map(({ id, label, unit, metric }) => ({
        id,
        label,
        value: formatTotal?.(metric.total) ?? formatUnit(metric.total, unit),
        note: <Comparison metric={metric} unit={unit} />,
      }))}
      selected={selected}
      onSelect={onSelect}
      size={formatTotal === undefined ? 'number' : 'words'}
    />
  )
}
