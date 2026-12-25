import { t } from '@lingui/core/macro'
import type { SelectOption } from '@/components/select-menu/ui/select-menu'
import type { MemberGroup, PeriodDays } from '../types/scope.types'

export const periodOptions = (): SelectOption<PeriodDays>[] => [
  { id: 7, label: t`Last 7 days` },
  { id: 28, label: t`Last 28 days` },
  { id: 90, label: t`Last 90 days` },
]

export const groupOptions = (): SelectOption<MemberGroup>[] => [
  { id: 'ALL', label: t`All members` },
  { id: 'MEMBERS', label: t`Without us` },
  { id: 'TEAM', label: t`Only us` },
]
