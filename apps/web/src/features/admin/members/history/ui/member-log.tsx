import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { FittedRows } from '@/components/data-table/ui/fitted-rows'
import { ActionMail, formatAction, REASON_LABELS, type ModerationAction } from '@/features/admin/actions'
import { Blank, PagedRegion } from '@/features/admin/frame'
import { formatMoment } from '@/lib/dates/dates.formatters'
import { memberActionsQuery } from '../hooks/member-actions.queries'

function Outcome({ action }: Readonly<{ action: ModerationAction }>) {
  if (action.undoneAt !== null) return <span className='text-muted-foreground'>{t`Undone`}</span>

  return action.reason === null ? <Blank /> : <span className='max-[680px]:whitespace-normal'>{i18n.t(REASON_LABELS[action.reason])}</span>
}

const columns = (): readonly Column<ModerationAction>[] => [
  {
    id: 'doneAt',
    label: t`When`,
    cell: (action) => <span className='inline-block text-muted-foreground min-[681px]:min-w-[162px]'>{formatMoment(action.doneAt)}</span>,
  },
  { id: 'kind', label: t`Action`, cell: (action) => <b className='font-semibold max-[680px]:whitespace-normal'>{formatAction(action)}</b> },
  { id: 'outcome', label: t`Reason or status`, cell: (action) => <Outcome action={action} /> },
  { id: 'mail', label: t`Mail`, cell: (action) => <ActionMail action={action} /> },
]

function LogPages({ memberId, size }: Readonly<{ memberId: number; size: number }>) {
  const [page, setPage] = useState(0)
  const read = useQuery(memberActionsQuery(memberId, page, size))

  return (
    <PagedRegion read={read} page={page} pageSize={size} onPage={setPage}>
      {({ actions }) => (
        <DataTable
          label={t`Moderation actions`}
          rows={actions}
          pageSize={size}
          rowKey={(action) => action.id}
          columns={columns()}
          empty={t`No issues with this account.`}
        />
      )}
    </PagedRegion>
  )
}

/** What the team did about a member, newest first. */
export function MemberLog({ memberId }: Readonly<{ memberId: number }>) {
  return <FittedRows>{(rows) => <LogPages key={rows} memberId={memberId} size={rows} />}</FittedRows>
}
