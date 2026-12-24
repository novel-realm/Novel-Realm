import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

export function novelRankingQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/novels', { query }), placeholderData: keepPreviousData }
}

export function sourceRankingQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/sources', { query }), placeholderData: keepPreviousData }
}

export function chapterRankingQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/chapters', { query }), placeholderData: keepPreviousData }
}

export function memberRankingQuery(query: ScopeQuery) {
  return { ...readOptions('/api/admin/insight/members', { query }), placeholderData: keepPreviousData }
}
