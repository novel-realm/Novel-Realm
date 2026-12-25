import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { ACTION_LABELS, SUSPENSION_LABELS } from '../constants/action-labels.constants'
import type { ModerationAction, SuspensionLength } from '../types/action.types'

function whatWasDone({ kind, detail }: ModerationAction): string {
  if (detail !== null && kind === 'HID_UNTIL_CHAPTER') return t`Hidden until chapter ${detail}`

  const label = i18n.t(ACTION_LABELS[kind])

  return detail !== null && kind === 'RENAMED' ? `${label} (${detail})` : label
}

/** « for 7 days » or « permanently », after « suspended » or « suspend ». */
export function formatSuspension(length: SuspensionLength): string {
  if (length === 'FINAL') return t`permanently`

  const days = i18n.t(SUSPENSION_LABELS[length])

  return t`for ${days}`
}

/** « Message hidden, suspended for 7 days »: an action of the log, with the chapter, the pseudo or the suspension it set. */
export function formatAction(action: ModerationAction): string {
  const done = whatWasDone(action)

  if (action.suspension === null) return done

  const length = formatSuspension(action.suspension)

  return action.kind === 'SUSPENDED' ? t`Suspended ${length}` : t`${done}, suspended ${length}`
}
