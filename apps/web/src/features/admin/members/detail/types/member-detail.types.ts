import type { ApiResponse } from '@/lib/api/api.call'

export type MemberDetail = ApiResponse<'/api/admin/insight/members/{id}', 'get'>
