import { useQuery } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { useLocation, useParams } from 'react-router'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { GroupFilter, PeriodFilter, useScope } from '@/features/admin/scope'
import { sourcesQuery } from '../hooks/sources.queries'
import { SourceComparison } from './source-comparison'

/** Where members read from. The address may name a source: a link to it, even from this page, opens what is read there. */
export function SourcesScreen() {
  const { days, group } = useScope()
  const { key } = useLocation()
  const { source } = useParams()
  const read = useQuery(sourcesQuery({ days, group }))

  return (
    <AdminPage
      title={t`Sources`}
      controls={
        <>
          <GroupFilter />
          <PeriodFilter />
        </>
      }
    >
      <PageRegion read={read}>{(answer) => <SourceComparison key={key} answer={answer} asked={source} />}</PageRegion>
    </AdminPage>
  )
}
