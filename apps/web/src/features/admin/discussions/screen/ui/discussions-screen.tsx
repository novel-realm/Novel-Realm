import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { metricItems, MetricBoard } from '@/features/admin/metrics'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { discussionsQuery } from '../hooks/discussions.queries'
import { DiscussionLists } from './discussion-lists'

const CHART_HEIGHT = 220

/** What members write to each other in the open. */
export function DiscussionsScreen() {
  const { days, group } = useScope()
  const read = useQuery(discussionsQuery({ days, group }))

  return (
    <AdminPage
      title={t`Discussions`}
      controls={
        <>
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>
        {({ metrics, period, novels, members }) => (
          <>
            <MetricBoard items={metricItems(metrics)} period={period} height={CHART_HEIGHT} />
            <DiscussionLists novels={novels} members={members} />
          </>
        )}
      </PageRegion>
    </AdminPage>
  )
}
