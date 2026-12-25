import { keepPreviousData } from '@tanstack/react-query'
import type { MemberGroup } from '@/features/admin/scope'
import { readOptions } from '@/lib/api/api.query'

/** The phones as they are today: no period changes them. */
export function applicationQuery(group: MemberGroup) {
  return { ...readOptions('/api/admin/insight/application', { query: { group } }), placeholderData: keepPreviousData }
}
