import { keepPreviousData } from '@tanstack/react-query'
import type { PeriodDays } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** A member in detail, with their figures of the period. */
export function memberQuery(id: number, days: PeriodDays) {
  return { ...readOptions('/api/admin/insight/members/{id}', { path: { id }, query: { days } }), placeholderData: keepPreviousData }
}
