import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

export function sourcesQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/sources', { query }), placeholderData: keepPreviousData }
}

export function sourceNovelsQuery(scope: ScopeQuery, source: string) {
  return { ...readOptions('/api/admin/insight/novels', { query: { ...scope, source } }), placeholderData: keepPreviousData }
}

export function sourceReadersQuery(scope: ScopeQuery, source: string) {
  return { ...readOptions('/api/admin/insight/members', { query: { ...scope, source } }), placeholderData: keepPreviousData }
}
