import { t } from '@lingui/core/macro'
import { metricItems, type MetricItem } from '@/features/admin/metrics'
import type { MetricResponse } from '@/lib/api/schema'

/** The figures of a novel. All that is written about it is a comment or a review, which the lists count as comments. */
export function novelMetrics(metrics: readonly MetricResponse[]): MetricItem[] {
  const label = t`Comments`

  return metricItems(metrics).map((item) => (item.id === 'MESSAGES' ? { ...item, label, legend: t`${label} by day` } : item))
}
