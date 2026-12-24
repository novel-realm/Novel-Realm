import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** The novels read in the period, from one source or from all of them when `source` is null. */
export function novelsQuery(scope: ScopeQuery, source: string | null) {
  return {
    ...readOptions('/api/admin/insight/novels', { query: source === null ? scope : { ...scope, source } }),
    placeholderData: keepPreviousData,
  }
}

/** The sources the list can be narrowed to. */
export function sourceChoicesQuery(scope: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/sources', { query: scope }), placeholderData: keepPreviousData }
}
