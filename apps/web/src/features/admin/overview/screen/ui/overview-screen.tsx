import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { Columns } from '@/components/columns/ui/columns'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { TextLink } from '@/components/text-link/ui/text-link'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { metricItems, MetricBoard } from '@/features/admin/metrics'
import { FirstStepsTable } from '@/features/admin/retention'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { paths } from '@/lib/routing/paths.constants'
import { LatestMessages } from '../../latest/ui/latest-messages'
import { NewestMembers } from '../../latest/ui/newest-members'
import { RankingTabs } from '../../rankings/ui/ranking-tabs'
import { TodoList } from '../../todo/ui/todo-list'
import { overviewQuery } from '../hooks/overview.queries'

/** The first page: the figures of the period, what waits for the team, then what is read and who came. */
export function OverviewScreen() {
  const { days, group } = useScope()
  const overview = useQuery(overviewQuery({ days, group }))

  return (
    <AdminPage
      title={t`Overview`}
      controls={
        <>
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={overview}>
        {({ metrics, period, todo, firstSteps, languages, newestMembers }) => (
          <>
            <MetricBoard
              items={metricItems(metrics)}
              period={period}
              aside={
                <>
                  <TodoList todo={todo} />
                  <SectionHeading title={t`New members’ first steps`}>
                    <TextLink to={paths.admin.retention}>{t`Retention`}</TextLink>
                  </SectionHeading>
                  <FirstStepsTable steps={firstSteps} />
                </>
              }
            />
            <div className='mt-[22px] mb-3.5'>
              <RankingTabs languages={languages} />
            </div>
            <Columns layout='halves' start={<NewestMembers members={newestMembers} />} end={<LatestMessages />} />
          </>
        )}
      </PageRegion>
    </AdminPage>
  )
}
