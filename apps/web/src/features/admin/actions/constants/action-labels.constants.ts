import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { ActionKind, ReportReason, SuspensionLength } from '../types/action.types'

export const REASON_LABELS: Readonly<Record<ReportReason, MessageDescriptor>> = {
  SPOILER: msg`Spoiler`,
  HARASSMENT: msg`Harassment`,
  INAPPROPRIATE: msg`Inappropriate content`,
  SPAM: msg`Spam`,
  IMPERSONATION: msg`Impersonation`,
  OTHER: msg`Other`,
}

export const SUSPENSION_LABELS: Readonly<Record<SuspensionLength, MessageDescriptor>> = {
  ONE_DAY: msg`1 day`,
  SEVEN_DAYS: msg`7 days`,
  THIRTY_DAYS: msg`30 days`,
  FINAL: msg`Permanent`,
}

/** What was done, as the log and the messages of the page say it. */
export const ACTION_LABELS: Readonly<Record<ActionKind, MessageDescriptor>> = {
  DISMISSED: msg`Nothing to report`,
  MARKED_SPOILER: msg`Marked as a spoiler`,
  HID_MESSAGE: msg`Message hidden`,
  HID_UNTIL_CHAPTER: msg`Hidden until a chapter`,
  CLEARED_PROFILE: msg`Picture and bio removed`,
  WARNED: msg`Warned`,
  SUSPENDED: msg`Suspended`,
  LIFTED_SUSPENSION: msg`Suspension lifted`,
  RENAMED: msg`Renamed`,
  RESET_PASSWORD: msg`Password replaced`,
}
