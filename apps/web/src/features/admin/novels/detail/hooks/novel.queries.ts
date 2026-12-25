import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** A novel in detail, with its figures of the period. */
export function novelQuery(id: number, query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/novels/{id}', { path: { id }, query }), placeholderData: keepPreviousData }
}
