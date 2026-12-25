import { t } from '@lingui/core/macro'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useToast } from '@/components/toast/hooks/use-toast'
import { under } from '@/lib/api/api.query'
import { formatAction } from '../lib/action-text.formatters'
import type { ModerationAction } from '../types/action.types'
import { useUndoAction } from './actions.mutations'

const withoutCapital = (words: string) => words.charAt(0).toLowerCase() + words.slice(1)

/**
 * Runs an action of the team on a message or an account: every page of the admin space reads again, and a message says what
 * was done and offers to undo it. Nothing asks to confirm what can be undone. A dialog says itself why its action failed.
 */
export function useRunAction<Request>(run: (request: Request) => Promise<ModerationAction>, failureIn: 'toast' | 'dialog' = 'toast') {
  const client = useQueryClient()
  const show = useToast()
  const undo = useUndoAction()

  return useMutation({
    mutationFn: run,
    onSuccess: (action) => {
      const { pseudo } = action
      const done = withoutCapital(formatAction(action))

      show({
        message: t`${pseudo}: ${done}`,
        action: action.undoable
          ? {
              label: t`Undo`,
              onSelect: () => {
                undo.mutate(action.id)
              },
            }
          : undefined,
      })

      return client.invalidateQueries(under('/api/admin'))
    },
    onError: (error) => {
      if (failureIn === 'toast') show({ message: error.message })
    },
  })
}
