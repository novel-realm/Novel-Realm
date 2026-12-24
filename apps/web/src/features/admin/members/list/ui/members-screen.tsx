import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { membersQuery } from '../hooks/members.queries'
import { SegmentedMembers } from './segmented-members'

/** Who is here, who stopped coming, and who never opened a chapter. */
export function MembersScreen() {
  const { days, group } = useScope()
  const read = useQuery(membersQuery({ days, group }))

  return (
    <AdminPage
      title={t`Members`}
      controls={
        <>
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>{({ members }) => <SegmentedMembers members={members} />}</PageRegion>
    </AdminPage>
  )
}
