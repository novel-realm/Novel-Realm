import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { call } from '@/lib/api/api.call'
import { paths } from '@/lib/routing/paths.constants'
import { openAdminSession } from '../lib/admin-session.service'
import { ownProfileQuery } from './profile.queries'

export function useAdminSignIn() {
  const client = useQueryClient()

  return useMutation({
    mutationFn: openAdminSession,
    onSuccess: (profile) => {
      client.setQueryData(ownProfileQuery.queryKey, profile)
    },
  })
}

/** Goes back to the sign-in, and leaves nothing in the cache of what the member could read. */
export function useSignOut() {
  const client = useQueryClient()
  const navigate = useNavigate()

  return useMutation({
    mutationFn: () => call('post', '/api/auth/logout'),
    onSuccess: async () => {
      // The pages leave first: one still on the screen would ask again for what is cleared.
      await navigate(paths.admin.signIn, { replace: true })
      client.clear()
    },
  })
}
