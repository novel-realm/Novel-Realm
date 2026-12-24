import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

export function retentionQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/retention', { query }), placeholderData: keepPreviousData }
}
