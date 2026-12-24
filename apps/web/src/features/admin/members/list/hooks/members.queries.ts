import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** Every member of a group, with their reading of the period. */
export function membersQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/members', { query }), placeholderData: keepPreviousData }
}
