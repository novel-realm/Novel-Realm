import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { AsyncRegion } from '@/components/async-region/ui/async-region'
import { RegionError } from '@/components/async-region/ui/region-error'
import { ApiError } from '@/lib/api/api.error'
import { paths } from '@/lib/routing/paths.constants'
import { ownProfileQuery } from '../hooks/profile.queries'

/** Lets an administrator through, and sends anyone else to the sign-in, which brings them back to the page they asked for. */
export function AdminGate({ children }: Readonly<{ children: ReactNode }>) {
  const profile = useQuery(ownProfileQuery)
  const { pathname } = useLocation()
  const signIn = <Navigate to={paths.admin.signIn} state={{ from: pathname }} replace />

  return (
    <AsyncRegion
      read={profile}
      pending={null}
      failed={(error) =>
        error instanceof ApiError && error.status === 401 ? (
          signIn
        ) : (
          <div className='px-edge'>
            <RegionError message={t`The server does not answer.`} onRetry={() => void profile.refetch()} />
          </div>
        )
      }
    >
      {(member) => (member.admin ? children : signIn)}
    </AsyncRegion>
  )
}
