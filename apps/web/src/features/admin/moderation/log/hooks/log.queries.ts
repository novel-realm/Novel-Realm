import { keepPreviousData } from '@tanstack/react-query'
import { readOptions } from '@/lib/api/api.query'

/** A page of what the team did, newest first; the former page stays while the next one comes. */
export function logQuery(page: number, size: number) {
  return {
    ...readOptions('/api/admin/moderation/actions', { query: { page, size } }),
    placeholderData: keepPreviousData,
  }
}
