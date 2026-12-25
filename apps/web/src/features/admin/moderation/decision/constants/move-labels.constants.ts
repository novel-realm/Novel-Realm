import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { Move } from '../types/choice.types'

export const MOVE_LABELS: Readonly<Record<Move, MessageDescriptor>> = {
  MARK_SPOILER: msg`Mark as a spoiler`,
  HIDE: msg`Hide the message`,
  HIDE_UNTIL_CHAPTER: msg`Hide until a chapter`,
  CLEAR_PROFILE: msg`Remove the picture and the bio`,
  WARN: msg`Warn the member`,
}

/** The verb alone, before « and suspend for 7 days ». */
export const MOVE_VERBS: Readonly<Record<Move, MessageDescriptor>> = {
  MARK_SPOILER: msg`Mark`,
  HIDE: msg`Hide`,
  HIDE_UNTIL_CHAPTER: msg({ message: 'Hide', context: 'until a chapter' }),
  CLEAR_PROFILE: msg`Remove`,
  WARN: msg`Warn`,
}
