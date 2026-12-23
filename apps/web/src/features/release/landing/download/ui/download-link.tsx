import { useQuery } from '@tanstack/react-query'
import type { ComponentProps } from 'react'
import { LATEST_RELEASE_PAGE } from '../constants/download.constants'
import { latestReleaseQuery } from '../hooks/release.queries'

/** A link to the APK of the latest release, styled by whoever shows it. */
export function DownloadLink({ children, ...props }: Readonly<Omit<ComponentProps<'a'>, 'href'>>) {
  const { data: release } = useQuery(latestReleaseQuery)

  return (
    <a {...props} href={release?.apkUrl ?? LATEST_RELEASE_PAGE}>
      {children}
    </a>
  )
}
