import type { ApiResponse } from '@/lib/api/api.call'
import type { ChartUnit } from '@/components/chart/types/chart.types'

export type Metric = ApiResponse<'/api/admin/insight/overview', 'get'>['metrics'][number]
export type MetricKind = Metric['kind']

/** A figure with its words: what `MetricStrip` shows as a tab and `MetricChart` draws. */
export interface MetricItem {
  id: string
  label: string
  /** What the chart draws, such as « Lecteurs par jour ». */
  legend: string
  unit: ChartUnit
  metric: Metric
}
