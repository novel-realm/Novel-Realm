import { useQuery } from '@tanstack/react-query'
import { t } from '@lingui/core/macro'
import { useState } from 'react'
import { FittedRows } from '@/components/data-table/ui/fitted-rows'
import { AdminPage, PagedRegion } from '@/features/admin/frame'
import { ModerationTabs } from '../../tabs/ui/moderation-tabs'
import { logQuery } from '../hooks/log.queries'
import { LogTable } from './log-table'

function LogPages({ size }: Readonly<{ size: number }>) {
  const [page, setPage] = useState(0)
  const log = useQuery(logQuery(page, size))

  return (
    <PagedRegion read={log} page={page} pageSize={size} onPage={setPage}>
      {({ actions }) => <LogTable actions={actions} />}
    </PagedRegion>
  )
}

/** What the team did, newest first, a page of the API at a time. */
export function ModerationLogScreen() {
  return (
    <AdminPage title={t`Moderation`} tabs={<ModerationTabs />}>
      <FittedRows>{(rows) => <LogPages key={rows} size={rows} />}</FittedRows>
    </AdminPage>
  )
}
