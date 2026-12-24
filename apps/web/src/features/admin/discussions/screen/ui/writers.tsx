import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { QuietCount } from '@/features/admin/frame'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

type Writer = ApiResponse<'/api/admin/insight/discussions', 'get'>['members'][number]

/** A count of one kind of message, on the screens wide enough to tell them apart. */
function countColumn(id: string, label: string, count: (writer: Writer) => number): Column<Writer> {
  return {
    id,
    label,
    align: 'end',
    from: 'tablet',
    cell: (writer) => <QuietCount value={count(writer)} />,
    sortBy: count,
  }
}

/** The columns, for a meter against the one who writes the most and a share of all the messages. */
const columnsFor = (highest: number, total: number): readonly Column<Writer>[] => [
  {
    id: 'pseudo',
    label: t`Member`,
    cell: (writer) => <span className='block max-w-[220px] truncate max-[680px]:max-w-[132px]'>{writer.pseudo}</span>,
    sortBy: (writer) => writer.pseudo,
  },
  {
    id: 'messages',
    label: t`Messages`,
    align: 'end',
    cell: (writer) => <b className='font-semibold'>{formatCount(writer.messages)}</b>,
    sortBy: (writer) => writer.messages,
  },
  { id: 'meter', label: '', width: '14%', from: 'phone', cell: (writer) => <Meter share={writer.messages / highest} /> },
  { id: 'share', label: t`Share`, align: 'end', from: 'phone', cell: (writer) => formatShare(writer.messages / total) },
  countColumn('passages', t`Passages`, (writer) => writer.passageComments),
  countColumn('chapters', t`Chapters`, (writer) => writer.chapterComments),
  countColumn('feed', t`Feed`, (writer) => writer.feedMessages),
  countColumn('reviews', t`Reviews`, (writer) => writer.reviews),
  {
    id: 'lastAt',
    label: t`Last`,
    align: 'end',
    cell: (writer) => formatAgo(writer.lastAt),
    sortBy: (writer) => Date.parse(writer.lastAt),
  },
]

/** The members who wrote in the period, the most talkative first. */
export function Writers({ writers }: Readonly<{ writers: readonly Writer[] }>) {
  const counts = writers.map((writer) => writer.messages)
  const total = counts.reduce((sum, count) => sum + count, 0)

  return (
    <DataTable
      label={t`Members who write`}
      rows={writers}
      rowKey={(writer) => writer.memberId}
      rowHref={(writer) => paths.admin.member(writer.memberId)}
      columns={columnsFor(Math.max(...counts, 1), Math.max(total, 1))}
      empty={t`No one wrote during this period.`}
    />
  )
}
