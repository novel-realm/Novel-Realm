import { i18n } from '@lingui/core'
import { STATUS_LABELS } from '../constants/status-labels.constants'
import type { MemberStatusKind } from '../types/member.types'

const STATUS_CLASSES: Readonly<Record<MemberStatusKind, string>> = {
  SUSPENDED: 'text-destructive',
  NEW: '',
  ACTIVE: '',
  PAUSED: 'text-muted-foreground',
  GONE: 'text-muted-foreground',
}

/** Where a member stands: quiet for those who no longer come, red for those who may not write. */
export function MemberStatus({ status }: Readonly<{ status: MemberStatusKind }>) {
  return <span className={STATUS_CLASSES[status]}>{i18n.t(STATUS_LABELS[status])}</span>
}
