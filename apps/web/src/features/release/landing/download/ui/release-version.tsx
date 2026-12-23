import { useQuery } from '@tanstack/react-query'
import { useLanguage } from '../../language/hooks/use-language'
import { DOWNLOAD_COPY } from '../constants/download.constants'
import { latestReleaseQuery } from '../hooks/release.queries'

/** The price, and the version once the server has named it. */
export function ReleaseVersion() {
  const { data: release } = useQuery(latestReleaseQuery)
  const copy = DOWNLOAD_COPY[useLanguage().language]
  const version = release?.version ?? null

  return <span className='text-base text-muted-foreground'>{version === null ? copy.free : copy.version(version)}</span>
}
