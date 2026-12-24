import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { HeaderTab } from '@/features/admin/frame'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'
import { logQuery } from '../../log/hooks/log.queries'
import { openCasesQuery } from '../../queue/hooks/cases.queries'

function TabCount({ value }: Readonly<{ value: number | undefined }>) {
  return value !== undefined && <span className='ml-[5px] font-normal text-muted-foreground'>{formatCount(value)}</span>
}

/** The two pages of the moderation: what waits, and what was done. */
export function ModerationTabs() {
  const cases = useQuery(openCasesQuery)
  const log = useQuery(logQuery(0, 1))

  return (
    <>
      <HeaderTab to={paths.admin.moderation}>
        {t`To review`}
        <TabCount value={cases.data?.items.length} />
      </HeaderTab>
      <HeaderTab to={paths.admin.moderationLog}>
        {t`Log`}
        <TabCount value={log.data?.total} />
      </HeaderTab>
    </>
  )
}
