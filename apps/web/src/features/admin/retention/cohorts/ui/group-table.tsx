import { plural, t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank } from '@/features/admin/frame'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'

type RetentionGroup = ApiResponse<'/api/admin/insight/retention', 'get'>['firstNovels'][number]

interface GroupTableProps {
  /** What the members of a group share, such as « First novel ». */
  label: string
  groups: readonly RetentionGroup[]
  /** Writes the label of a group, null when it is unknown. */
  nameOf: (label: string | null) => string
}

const DAYS = [1, 7, 30]

const shareAfter = (group: RetentionGroup, day: number) => group.marks.find((mark) => mark.day === day)?.share ?? null

function dayColumn(day: number): Column<RetentionGroup> {
  return {
    id: `day-${String(day)}`,
    label: t`After ${plural(day, { one: '# day', other: '# days' })}`,
    align: 'end',
    ...(day === Math.max(...DAYS) && { from: 'phone' }),
    cell: (group) => {
      const share = shareAfter(group, day)

      return share === null ? <Blank /> : formatShare(share)
    },
    sortBy: (group) => shareAfter(group, day),
  }
}

/** How long the members who started the same way stay. */
export function GroupTable({ label, groups, nameOf }: Readonly<GroupTableProps>) {
  const largest = Math.max(1, ...groups.map(({ members }) => members))

  // Two novels may bear the same title: their rank tells them apart.
  const rows = groups.map((group, index) => ({ ...group, rank: index + 1 }))

  return (
    <DataTable
      label={label}
      rows={rows}
      rowKey={(group) => group.rank}
      columns={[
        {
          id: 'label',
          label,
          cut: true,
          width: '26%',
          cell: (group) => <span className={group.label === null ? 'text-muted-foreground' : 'font-medium'}>{nameOf(group.label)}</span>,
          sortBy: (group) => nameOf(group.label),
        },
        {
          id: 'members',
          label: t`Sign-ups`,
          align: 'end',
          cell: (group) => <span className='font-semibold'>{formatCount(group.members)}</span>,
          sortBy: (group) => group.members,
        },
        { id: 'meter', label: '', from: 'phone', width: '14%', cell: (group) => <Meter share={group.members / largest} /> },
        {
          id: 'finished',
          label: t`Chapter finished`,
          align: 'end',
          from: 'tablet',
          cell: (group) => formatShare(group.finishedShare),
          sortBy: (group) => group.finishedShare,
        },
        {
          id: 'kept',
          label: t`Novel kept`,
          align: 'end',
          from: 'tablet',
          cell: (group) => formatShare(group.keptShare),
          sortBy: (group) => group.keptShare,
        },
        ...DAYS.map(dayColumn),
      ]}
      empty={t`No one has signed up yet.`}
    />
  )
}
