import { keepPreviousData } from '@tanstack/react-query'
import { readOptions } from '@/lib/api/api.query'

/** A page of what the team did about a member, newest first. */
export function memberActionsQuery(memberId: number, page: number, size: number) {
  return {
    ...readOptions('/api/admin/moderation/actions', { query: { memberId, page, size } }),
    placeholderData: keepPreviousData,
  }
}
