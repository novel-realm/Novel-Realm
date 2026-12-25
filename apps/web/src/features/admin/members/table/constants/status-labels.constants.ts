import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import type { MemberStatusKind } from '../types/member.types'

export const STATUS_LABELS: Readonly<Record<MemberStatusKind, MessageDescriptor>> = {
  SUSPENDED: msg`Suspended`,
  NEW: msg`New`,
  ACTIVE: msg`Active`,
  PAUSED: msg`Paused`,
  GONE: msg`Gone`,
}
