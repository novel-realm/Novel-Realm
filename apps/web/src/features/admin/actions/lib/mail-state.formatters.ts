import { t } from '@lingui/core/macro'
import { formatMoment } from '@/lib/dates/dates.formatters'
import type { ModerationAction } from '../types/action.types'

/** Where the mail of an action stands: the API sends it two minutes later, and gives up after a day. */
export function formatMailState({ mail, undoneAt }: ModerationAction): { label: string; detail: string } | null {
  if (mail === null) return null

  if (mail.sentAt !== null) {
    const moment = formatMoment(mail.sentAt)

    return { label: t`Sent`, detail: t`Sent on ${moment}` }
  }

  if (mail.waiting) return { label: t`Waiting`, detail: t`Leaves 2 to 3 minutes after the decision, unless you undo it.` }

  return {
    label: t`Not sent`,
    detail:
      undoneAt === null
        ? t`Not sent: the suspension was lifted first, or the mail server did not answer.`
        : t`Not sent: the action was undone first.`,
  }
}
