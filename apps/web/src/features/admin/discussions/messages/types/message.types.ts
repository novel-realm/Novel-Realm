import type { ApiResponse } from '@/lib/api/api.call'

export type Message = ApiResponse<'/api/admin/insight/messages', 'get'>['messages'][number]
