import { useQuery } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { ModerationTabs } from '../../tabs/ui/moderation-tabs'
import { openCasesQuery } from '../hooks/cases.queries'
import { CaseDesk } from './case-desk'

/** What members reported and nobody has settled yet. */
export function ModerationScreen() {
  const cases = useQuery(openCasesQuery)
  const isWaiting = cases.data !== undefined && cases.data.items.length > 0

  return (
    <AdminPage title={t`Moderation`} tabs={<ModerationTabs />} isFull={isWaiting}>
      <PageRegion read={cases}>
        {({ items }) => {
          const [first] = items

          return first === undefined ? (
            <p className='py-[34px] text-muted-foreground'>{t`Everything is reviewed. New reports will appear here.`}</p>
          ) : (
            <CaseDesk cases={items} first={first} />
          )
        }}
      </PageRegion>
    </AdminPage>
  )
}
