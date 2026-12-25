import { t } from '@lingui/core/macro'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useToast } from '@/components/toast/hooks/use-toast'
import { call } from '@/lib/api/api.call'
import { under } from '@/lib/api/api.query'

/** Takes an action of the log back. */
export function useUndoAction() {
  const client = useQueryClient()
  const show = useToast()

  return useMutation({
    mutationFn: (id: number) => call('post', '/api/admin/moderation/actions/{id}/undo', { path: { id } }),
    onSuccess: () => {
      show({ message: t`Action undone` })

      return client.invalidateQueries(under('/api/admin'))
    },
    onError: (error) => {
      show({ message: error.message })
    },
  })
}
