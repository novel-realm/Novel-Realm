import type { ReactNode } from 'react'
import { useElementSize } from '@/components/chart/hooks/use-element-size'
import { Columns } from '@/components/columns/ui/columns'
import type { Period } from '@/features/admin/scope'
import { useMediaQuery } from '@/hooks/use-media-query'
import type { MetricItem } from '../types/metric.types'
import { MetricChart } from './metric-chart'

/** The line over the chart, and the few pixels that keep its days above the last line of the lists. */
const LEGEND_HEIGHT = 55

interface ChartBesideProps {
  item: MetricItem
  period: Period
  children: ReactNode
}

/** A chart that ends where the lists beside it end; under them, on a narrow screen, it keeps its own height. */
export function ChartBeside({ item, period, children }: Readonly<ChartBesideProps>) {
  const { ref, height } = useElementSize<HTMLDivElement>()
  const isBeside = useMediaQuery('(width >= 1180px)') && height > 0

  return (
    <Columns
      layout='aside'
      start={<MetricChart item={item} period={period} height={isBeside ? height - LEGEND_HEIGHT : undefined} />}
      end={<div ref={ref}>{children}</div>}
    />
  )
}
