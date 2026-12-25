import { useState, type ReactNode } from 'react'
import type { MemberGroup, PeriodDays } from '../types/scope.types'
import { ScopeContext } from './scope.context'

/** Keeps the period and the group from one page to the next. */
export function ScopeProvider({ children }: Readonly<{ children: ReactNode }>) {
  const [days, setDays] = useState<PeriodDays>(28)
  const [group, setGroup] = useState<MemberGroup>('ALL')

  return <ScopeContext value={{ days, group, setDays, setGroup }}>{children}</ScopeContext>
}
