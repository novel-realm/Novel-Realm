import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { DURATION_KINDS, METRIC_LABELS } from '../constants/metric-labels.constants'
import type { Metric, MetricItem } from '../types/metric.types'

/** The figures of a page under their usual names, in the order the API gives them. */
export function metricItems(metrics: readonly Metric[]): MetricItem[] {
  return metrics.map((metric) => {
    const label = i18n.t(METRIC_LABELS[metric.kind])

    return { id: metric.kind, label, legend: t`${label} by day`, unit: DURATION_KINDS.has(metric.kind) ? 'duration' : 'count', metric }
  })
}
