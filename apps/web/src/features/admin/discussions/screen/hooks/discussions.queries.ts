import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** What was written in the period, by novel and by member. */
export function discussionsQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/discussions', { query }), placeholderData: keepPreviousData }
}

/** The chapters people talked about in the period. */
export function chaptersQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/chapters', { query }), placeholderData: keepPreviousData }
}
