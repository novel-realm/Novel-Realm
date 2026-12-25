import { noticeToSend, type ReportReason } from '@/features/admin/actions'
import type { ModerationCaseDetailResponse, ModerationDecisionRequest } from '@/lib/api/schema'
import type { Choice, Move } from '../types/choice.types'

const isForSpoilers = (move: Move) => move === 'MARK_SPOILER' || move === 'HIDE_UNTIL_CHAPTER'

/** The moves the server allows on the case, the advised one first. */
export function movesOf(open: ModerationCaseDetailResponse): Move[] {
  return open.moves.filter((move) => move !== 'DISMISS')
}

/**
 * The move that goes with a reason: a spoiler stays for those who have read that far, the rest is hidden. The one already
 * chosen stays as long as it fits, and a warning fits any reason.
 */
export function moveFor(reason: ReportReason, moves: readonly Move[], current: Move): Move {
  const isSpoiler = reason === 'SPOILER'

  if (current === 'WARN' || isForSpoilers(current) === isSpoiler) return current

  return moves.find((move) => isForSpoilers(move) === isSpoiler) ?? current
}

/** The decision the server advises. A post waits for the last chapter until the moderator says which one it gives away. */
export function advisedChoice(open: ModerationCaseDetailResponse, move: Move): Choice {
  return { move, reason: open.summary.reason, chapter: String(open.chapters), suspension: null }
}

/** What the API is sent. The author is told nothing when the message is empty. */
export function decisionOf(choice: Choice, message: string): ModerationDecisionRequest {
  const { move, reason, suspension } = choice

  return {
    move,
    reason,
    suspension,
    chapter: move === 'HIDE_UNTIL_CHAPTER' ? Number(choice.chapter) : null,
    message: noticeToSend(message),
  }
}

/** Settles the reports without a cause: nothing is done, and nobody is told. */
export function dismissalOf(open: ModerationCaseDetailResponse): ModerationDecisionRequest {
  return { move: 'DISMISS', reason: open.summary.reason, chapter: null, suspension: null, message: null }
}
