import { i18n } from '@lingui/core'
import type { MessageDescriptor } from '@lingui/core'
import { msg, t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount } from '@/features/admin/frame'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'

type AppVersion = ApiResponse<'/api/admin/insight/application', 'get'>['versions'][number]

const STATUSES: Readonly<Record<AppVersion['status'], { label: MessageDescriptor; tone: string }>> = {
  LATEST: { label: msg`Up to date`, tone: 'text-foreground' },
  ACCEPTED: { label: msg`Accepted`, tone: 'text-muted-foreground' },
  BLOCKED: { label: msg`Blocked`, tone: 'text-destructive' },
}

function versionColumns(phones: number): Column<AppVersion>[] {
  return [
    {
      id: 'version',
      label: t`Version`,
      cell: (row) => <span className='font-medium'>{row.version}</span>,
      sortBy: (row) => row.version,
    },
    {
      id: 'members',
      label: t`Members`,
      align: 'end',
      cell: (row) => <span className='font-semibold'>{formatCount(row.members)}</span>,
      sortBy: (row) => row.members,
    },
    { id: 'meter', label: '', from: 'phone', width: '24%', cell: (row) => <Meter share={row.members / phones} /> },
    { id: 'share', label: t`Share`, align: 'end', cell: (row) => formatShare(row.members / phones) },
    {
      id: 'activeMembers',
      label: t`Active 7 d`,
      align: 'end',
      from: 'phone',
      cell: (row) => <QuietCount value={row.activeMembers} />,
      sortBy: (row) => row.activeMembers,
    },
    {
      id: 'notifications',
      label: t`Notifications`,
      align: 'end',
      from: 'tablet',
      cell: (row) => {
        if (row.members === 0) return <Blank />

        const members = formatCount(row.members)

        return (
          <>
            {formatCount(row.notificationsEnabled)} <span className='text-muted-foreground'>{t`of ${members}`}</span>
          </>
        )
      },
    },
    {
      id: 'status',
      label: t`State`,
      align: 'end',
      from: 'phone',
      cell: (row) => <span className={STATUSES[row.status].tone}>{i18n.t(STATUSES[row.status].label)}</span>,
    },
  ]
}

interface VersionTableProps {
  versions: readonly AppVersion[]
  /** Every phone the server knows, against which the share of a version is told. */
  phones: number
}

export function VersionTable({ versions, phones }: Readonly<VersionTableProps>) {
  return (
    <DataTable
      label={t`Installed versions`}
      rows={versions}
      rowKey={(row) => row.version}
      columns={versionColumns(Math.max(1, phones))}
      empty={t`No known phone.`}
    />
  )
}
