import { t } from '@lingui/core/macro'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useToast } from '@/components/toast/hooks/use-toast'
import { noticeToSend, useRunAction, type ReportReason, type SuspensionLength } from '@/features/admin/actions'
import { call } from '@/lib/api/api.call'
import { under } from '@/lib/api/api.query'

export function useRenameMember(id: number) {
  return useRunAction(
    (pseudo: string) => call('put', '/api/admin/moderation/members/{id}/pseudo', { path: { id }, body: { pseudo } }),
    'dialog',
  )
}

interface Suspension {
  length: SuspensionLength
  reason: ReportReason
  notice: string
}

/** The app only says that the account is suspended: the notice gives the reason and the length. */
export function useSuspendMember(id: number) {
  return useRunAction(({ length, reason, notice }: Suspension) => {
    const message = noticeToSend(notice)

    return call('put', '/api/admin/moderation/members/{id}/suspension', { path: { id }, body: { length, reason, message } })
  }, 'dialog')
}

export function useLiftSuspension(id: number) {
  return useRunAction(() => call('delete', '/api/admin/moderation/members/{id}/suspension', { path: { id } }))
}

/**
 * Replaces the password of a member by a temporary one, handed to `onPassword` alone: an answer of the mutation would stay
 * in the cache of TanStack Query after the dialog closes.
 */
export function useResetPassword(id: number, onPassword: (password: string) => void) {
  const client = useQueryClient()

  return useMutation({
    mutationFn: async () => {
      const { password } = await call('post', '/api/admin/moderation/members/{id}/temporary-password', { path: { id } })

      onPassword(password)
    },
    onSuccess: () => client.invalidateQueries(under('/api/admin/moderation')),
  })
}

/** Counts a member with the team or with the others. It is no action on the account: the log does not hold it. */
export function useSetTeam({ id, pseudo }: { id: number; pseudo: string }) {
  const client = useQueryClient()
  const show = useToast()

  return useMutation({
    mutationFn: (team: boolean) => call('put', '/api/admin/moderation/members/{id}/team', { path: { id }, body: { team } }),
    onSuccess: (_, team) => {
      show({ message: team ? t`${pseudo} counts with us` : t`${pseudo} counts with members` })

      return client.invalidateQueries(under('/api/admin/insight'))
    },
    onError: (error) => {
      show({ message: error.message })
    },
  })
}
