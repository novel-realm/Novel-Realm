import type { ApiResponse } from '@/lib/api/api.call'

/** The days a page of figures covers, the last one being today. */
export type PeriodDays = 7 | 28 | 90

/** Whose figures: everyone, everyone but the team, or the team alone. */
export type MemberGroup = 'ALL' | 'MEMBERS' | 'TEAM'

export type Period = ApiResponse<'/api/admin/insight/overview', 'get'>['period']

/** What a read that follows the two filters asks for. */
export interface ScopeQuery {
  days: PeriodDays
  group: MemberGroup
}
