import { createContext } from 'react'
import type { MemberGroup, PeriodDays } from '../types/scope.types'

interface Scope {
  days: PeriodDays
  group: MemberGroup
  setDays: (days: PeriodDays) => void
  setGroup: (group: MemberGroup) => void
}

export const ScopeContext = createContext<Scope | null>(null)
