import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { formatNotice, formatSuspension } from '@/features/admin/actions'
import { MOVE_LABELS, MOVE_VERBS } from '../constants/move-labels.constants'
import { HAPPENED } from '../constants/notice-words.constants'
import type { Choice } from '../types/choice.types'

/** What the button of the decision does: « Hide until chapter 540 », « Hide and suspend for 7 days ». */
export function formatDecision({ move, chapter, suspension }: Choice): string {
  if (suspension !== null) {
    const verb = i18n.t(MOVE_VERBS[move])
    const length = formatSuspension(suspension)

    return t`${verb} and suspend ${length}`
  }

  return move === 'HIDE_UNTIL_CHAPTER' && chapter !== '' ? t`Hide until chapter ${chapter}` : i18n.t(MOVE_LABELS[move])
}

/** The mail to the author, as it is proposed. */
export function formatDecisionNotice(choice: Choice): string {
  return formatNotice(HAPPENED[choice.move](choice.chapter), choice)
}
