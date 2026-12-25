import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** As many as « Latest sign-ups » shows members, so that the two lists end together. */
const SHOWN = 6

export function latestMessagesQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/messages', { query: { ...query, size: SHOWN } }), placeholderData: keepPreviousData }
}
