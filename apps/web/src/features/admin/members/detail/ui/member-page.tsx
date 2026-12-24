import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { metricItems, MetricBoard } from '@/features/admin/metrics'
import { PeriodFilter, useScope } from '@/features/admin/scope'
import { ApiError } from '@/lib/api/api.error'
import { paths } from '@/lib/routing/paths.constants'
import { MemberHistory } from '../../history/ui/member-history'
import { MemberActions } from '../../supervision/ui/member-actions'
import { memberQuery } from '../hooks/member.queries'
import { MemberFacts } from './member-facts'
import { MissingMember } from './missing-member'

const NOT_FOUND = 404
const CHART_HEIGHT = 220

/** What is known of a member, what they read and wrote, and what the team can do about their account. */
export function MemberPage({ id }: Readonly<{ id: number }>) {
  const { days } = useScope()
  const read = useQuery(memberQuery(id, days))
  const { data: detail, error } = read

  if (detail === undefined && error instanceof ApiError && error.status === NOT_FOUND) return <MissingMember />

  return (
    <AdminPage
      title={detail?.member.pseudo ?? t`Member`}
      parent={{ label: t`Members`, to: paths.admin.members }}
      controls={
        <>
          {detail !== undefined && <MemberActions detail={detail} />}
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>
        {(shown) => (
          <>
            <MemberFacts detail={shown} />
            <MetricBoard items={metricItems(shown.metrics)} period={shown.period} height={CHART_HEIGHT} />
            <MemberHistory detail={shown} />
          </>
        )}
      </PageRegion>
    </AdminPage>
  )
}
