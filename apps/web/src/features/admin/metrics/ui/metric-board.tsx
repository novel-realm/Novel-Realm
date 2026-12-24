import { useState, type ReactNode } from 'react'
import type { Period } from '@/features/admin/scope'
import type { MetricItem } from '../types/metric.types'
import { ChartBeside } from './chart-beside'
import { MetricChart } from './metric-chart'
import { MetricStrip } from './metric-strip'

interface MetricBoardProps {
  items: readonly MetricItem[]
  period: Period
  height?: number | undefined
  /** Short lists that stand beside the chart, which then takes their height. */
  aside?: ReactNode
}

/** The key figures of a page over the chart of the one that is chosen, the first to begin with. */
export function MetricBoard({ items, period, height, aside }: Readonly<MetricBoardProps>) {
  const [chosen, setChosen] = useState<string | null>(null)
  const item = items.find(({ id }) => id === chosen) ?? items[0]

  if (item === undefined) return null

  return (
    <>
      <MetricStrip items={items} selected={item.id} onSelect={setChosen} />
      {aside === undefined ? (
        <MetricChart item={item} period={period} height={height} />
      ) : (
        <ChartBeside item={item} period={period}>
          {aside}
        </ChartBeside>
      )}
    </>
  )
}
