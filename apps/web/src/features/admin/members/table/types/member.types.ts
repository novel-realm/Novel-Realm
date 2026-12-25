import type { ApiResponse } from '@/lib/api/api.call'

export type Member = ApiResponse<'/api/admin/insight/members', 'get'>['members'][number]
export type MemberStatusKind = Member['status']
