import { REASON_WORDS, SUSPENSION_WORDS } from '../constants/notice-words.constants'
import type { ReportReason, SuspensionLength } from '../types/action.types'

interface Sanction {
  reason: ReportReason
  suspension: SuspensionLength | null
}

/** The mail to a member: what happened, why and what they can no longer do. */
export function formatNotice(happened: string, { reason, suspension }: Sanction): string {
  return [
    happened,
    ...(reason === 'OTHER' ? [] : [`Reason: ${REASON_WORDS[reason]}.`]),
    ...(suspension === null ? [] : [SUSPENSION_WORDS[suspension]]),
  ].join(' ')
}

/** What the API is sent: nothing for a notice left empty, and then no mail leaves. */
export function noticeToSend(notice: string): string | null {
  const words = notice.trim()

  return words === '' ? null : words
}
