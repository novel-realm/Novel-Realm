import { use } from 'react'
import { InvariantError } from '@/lib/errors/invariant-error'
import { ScopeContext } from '../state/scope.context'

/** The period and the group the pages of figures share: `{ days, group }` is the query of their reads. */
export function useScope() {
  const scope = use(ScopeContext)

  if (scope === null) throw new InvariantError('useScope is read outside ScopeProvider')

  return scope
}
