import type { ApiResponse } from '@/lib/api/api.call'

/** A line of the log of the team, which every action on a message or an account answers. */
export type ModerationAction = ApiResponse<'/api/admin/moderation/actions', 'get'>['actions'][number]
export type ActionKind = ModerationAction['kind']
export type ReportReason = NonNullable<ModerationAction['reason']>
export type SuspensionLength = NonNullable<ModerationAction['suspension']>

/** Where a message stands, under the names the API gives a report on it. */
export type MessageKind = ApiResponse<'/api/admin/insight/messages', 'get'>['messages'][number]['kind']
