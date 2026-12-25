import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { MessageKind } from '@/features/admin/actions'

export const KIND_LABELS: Readonly<Record<MessageKind, MessageDescriptor>> = {
  PASSAGE_COMMENT: msg`Passage`,
  CHAPTER_COMMENT: msg`Chapter`,
  REVIEW: msg`Review`,
  POST: msg`Feed`,
  REPLY: msg`Reply`,
}

/** The kinds written in the feed, where a message may speak of no novel. */
export const FEED_KINDS: ReadonlySet<MessageKind> = new Set(['POST', 'REPLY'])
