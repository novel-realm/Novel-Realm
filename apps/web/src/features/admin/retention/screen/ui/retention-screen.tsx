import { plural, t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { Columns } from '@/components/columns/ui/columns'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { CohortTabs } from '../../cohorts/ui/cohort-tabs'
import { PresenceCurve } from '../../curve/ui/presence-curve'
import { RetentionFigures } from '../../figures/ui/retention-figures'
import { FirstStepsTable } from '../../first-steps/ui/first-steps-table'
import { retentionQuery } from '../hooks/retention.queries'

/** Whether the members who join come back, and what the ones who stay began with. */
export function RetentionScreen() {
  const { days, group } = useScope()
  const read = useQuery(retentionQuery({ days, group }))

  return (
    <AdminPage
      title={t`Retention`}
      controls={
        <>
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>
        {(retention) => {
          const { joined } = retention.firstSteps

          return (
            <>
              <RetentionFigures retention={retention} />
              <Columns
                layout='aside'
                start={<PresenceCurve shares={retention.curve} />}
                end={
                  <>
                    <SectionHeading title={t`First steps`}>
                      <span className='text-muted-foreground'>{plural(joined, { one: '# sign-up', other: '# sign-ups' })}</span>
                    </SectionHeading>
                    <FirstStepsTable steps={retention.firstSteps} />
                  </>
                }
              />
              <div className='mt-3.5'>
                <CohortTabs retention={retention} />
              </div>
            </>
          )
        }}
      </PageRegion>
    </AdminPage>
  )
}
