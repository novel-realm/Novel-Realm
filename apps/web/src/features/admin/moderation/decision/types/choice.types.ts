import type { ReportReason, SuspensionLength } from '@/features/admin/actions'
import type { ModerationMoveKind } from '@/lib/api/schema'

/** What a moderator can do besides settling the case without a cause. */
export type Move = Exclude<ModerationMoveKind, 'DISMISS'>

/** What the form of the decision holds. */
export interface Choice {
  move: Move
  reason: ReportReason
  /** As it is typed: the field may be empty for a moment. */
  chapter: string
  suspension: SuspensionLength | null
}
