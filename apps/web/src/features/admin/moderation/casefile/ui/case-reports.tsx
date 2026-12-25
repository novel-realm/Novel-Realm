import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { Link } from 'react-router'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { REASON_LABELS } from '@/features/admin/actions'
import type { CaseReportResponse } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

const columns = (): readonly Column<CaseReportResponse>[] => [
  {
    id: 'reporter',
    label: t`Reported by`,
    width: '112px',
    cell: (report) => (
      <Link
        to={paths.admin.member(report.memberId)}
        className='block max-w-[94px] truncate font-medium underline-offset-[3px] hover:underline max-[680px]:py-3'
      >
        {report.pseudo}
      </Link>
    ),
  },
  { id: 'reason', label: t`Reason`, width: '112px', cell: (report) => i18n.t(REASON_LABELS[report.reason]) },
  {
    id: 'detail',
    label: t`Details`,
    cell: (report) =>
      report.detail === null ? (
        <span className='text-muted-foreground'>{t({ message: 'None', context: 'detail' })}</span>
      ) : (
        <span className='wrap-anywhere whitespace-normal'>{report.detail}</span>
      ),
  },
]

function ReadUpTo({ report }: Readonly<{ report: CaseReportResponse }>) {
  if (report.readUpTo === null) return <span className='text-muted-foreground'>{t`Not opened`}</span>

  const number = formatCount(report.readUpTo)

  return t`ch. ${number}`
}

const readUpToColumn = (): Column<CaseReportResponse> => ({
  id: 'read',
  label: t`Read up to`,
  width: '104px',
  align: 'end',
  from: 'phone',
  cell: (report) => <ReadUpTo report={report} />,
})

interface CaseReportsProps {
  reports: readonly CaseReportResponse[]
  /** How far the reporters had read only says something of a novel. */
  isOnNovel: boolean
}

export function CaseReports({ reports, isOnNovel }: Readonly<CaseReportsProps>) {
  return (
    <DataTable
      label={t`Reports`}
      columns={isOnNovel ? [...columns(), readUpToColumn()] : columns()}
      rows={reports}
      rowKey={(report) => report.id}
      empty={t`No report.`}
    />
  )
}
