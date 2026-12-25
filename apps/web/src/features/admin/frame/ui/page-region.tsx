import { t } from '@lingui/core/macro'
import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { AsyncRegion, type RegionRead } from '@/components/async-region/ui/async-region'
import { RegionError } from '@/components/async-region/ui/region-error'
import { ApiError } from '@/lib/api/api.error'
import { paths } from '@/lib/routing/paths.constants'

interface PageRegionProps<T> {
  read: RegionRead<T> & { refetch: () => unknown }
  children: (data: T) => ReactNode
}

/**
 * What a page shows of a read: nothing for a short wait, then a word; the reason of a failure and a way to try again; and
 * the sign-in once the session has ended.
 */
export function PageRegion<T>({ read, children }: Readonly<PageRegionProps<T>>) {
  const { pathname } = useLocation()

  return (
    <AsyncRegion
      read={read}
      pending={
        <p role='status' className='animate-in py-[34px] text-muted-foreground delay-300 fade-in fill-mode-backwards'>
          {t`Loading…`}
        </p>
      }
      failed={(error) => {
        const isAnswer = error instanceof ApiError

        if (isAnswer && error.status === 401) return <Navigate to={paths.admin.signIn} state={{ from: pathname }} replace />

        return <RegionError message={isAnswer ? error.message : t`The server does not answer.`} onRetry={() => void read.refetch()} />
      }}
    >
      {children}
    </AsyncRegion>
  )
}
