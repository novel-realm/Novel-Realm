import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { REASON_LABELS, SUSPENSION_LABELS, type ReportReason, type SuspensionLength } from '@/features/admin/actions'

const REASONS: readonly ReportReason[] = ['SPOILER', 'HARASSMENT', 'INAPPROPRIATE', 'SPAM', 'IMPERSONATION', 'OTHER']
const LENGTHS: readonly SuspensionLength[] = ['ONE_DAY', 'SEVEN_DAYS', 'THIRTY_DAYS', 'FINAL']

export const reasonOptions = () => REASONS.map((id) => ({ id, label: i18n.t(REASON_LABELS[id]) }))

export const suspensionOptions = () => [
  { id: null, label: t({ message: 'None', context: 'suspension' }) },
  ...LENGTHS.map((id) => ({ id, label: i18n.t(SUSPENSION_LABELS[id]) })),
]
