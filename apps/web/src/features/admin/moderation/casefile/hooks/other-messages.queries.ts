import { readOptions } from '@/lib/api/api.query'

/** The last messages of a member, one more than the page shows: the reported one is often among them. */
export function lastMessagesQuery(memberId: number) {
  return readOptions('/api/admin/insight/messages', { query: { memberId, days: 90, size: 9 } })
}
