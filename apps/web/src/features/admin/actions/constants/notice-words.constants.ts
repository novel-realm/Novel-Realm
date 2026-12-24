import type { ReportReason, SuspensionLength } from '../types/action.types'

/** The mails to the members are in English, whatever the language the space is read in. « Other » tells them nothing. */
export const REASON_WORDS: Readonly<Record<Exclude<ReportReason, 'OTHER'>, string>> = {
  SPOILER: 'spoiler',
  HARASSMENT: 'harassment',
  INAPPROPRIATE: 'inappropriate content',
  SPAM: 'spam',
  IMPERSONATION: 'impersonation',
}

export const SUSPENSION_WORDS: Readonly<Record<SuspensionLength, string>> = {
  ONE_DAY: 'You cannot post for 1 day.',
  SEVEN_DAYS: 'You cannot post for 7 days.',
  THIRTY_DAYS: 'You cannot post for 30 days.',
  FINAL: 'You can no longer post.',
}
