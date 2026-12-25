import { keepPreviousData } from '@tanstack/react-query'
import type { ScopeQuery } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

type MessagesRequest = { page: number; size: number } & (ScopeQuery | { memberId: number })

/** A page of the messages of a period, or of everything a member wrote, newest first. */
export function messagesQuery(query: MessagesRequest) {
  return { ...readOptions('/api/admin/insight/messages', { query }), placeholderData: keepPreviousData }
}
