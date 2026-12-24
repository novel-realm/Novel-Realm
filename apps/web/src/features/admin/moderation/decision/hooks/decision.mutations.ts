import { useQueryClient } from '@tanstack/react-query'
import { useRunAction } from '@/features/admin/actions'
import { call } from '@/lib/api/api.call'
import type { ModerationDecisionRequest } from '@/lib/api/schema'
import { caseQuery } from '../../queue/hooks/cases.queries'
import { isAlreadySettled } from '../../queue/lib/refusal.helpers'

interface CaseDecision {
  id: number
  decision: ModerationDecisionRequest
}

/**
 * Decides on a case, then says so to the page, which opens the next one without waiting for every list to read again. A
 * case somebody else settled meanwhile is read again, for the page to show that it is closed.
 */
export function useDecideCase(onDecided: (id: number) => void) {
  const client = useQueryClient()
  const run = useRunAction(async ({ id, decision }: CaseDecision) => {
    const action = await call('post', '/api/admin/moderation/cases/{id}/decision', { path: { id }, body: decision })

    onDecided(id)

    return action
  })

  const decide = (request: CaseDecision) => {
    if (run.isPending) return

    run.mutate(request, {
      onError: (error) => {
        if (isAlreadySettled(error)) void client.resetQueries({ queryKey: caseQuery(request.id).queryKey })
      },
    })
  }

  return { decide, isPending: run.isPending }
}
