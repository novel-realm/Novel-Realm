import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { ModerationCaseResponse } from '@/lib/api/schema'

export const KIND_LABELS: Readonly<Record<ModerationCaseResponse['kind'], MessageDescriptor>> = {
  MEMBER: msg`Profile`,
  POST: msg`Feed post`,
  REPLY: msg`Feed reply`,
  CHAPTER_COMMENT: msg`Chapter comment`,
  PASSAGE_COMMENT: msg`Passage comment`,
  REVIEW: msg`Review`,
  MESSAGE: msg`Private message`,
  CONVERSATION: msg`Private conversation`,
}

/** What of a private talk the team is not shown. */
export const PRIVACY_NOTES: Readonly<Partial<Record<ModerationCaseResponse['kind'], MessageDescriptor>>> = {
  MESSAGE: msg`Only the reported message is shared. The rest of the conversation stays private.`,
  CONVERSATION: msg`The whole conversation is reported. Its messages stay private.`,
}
