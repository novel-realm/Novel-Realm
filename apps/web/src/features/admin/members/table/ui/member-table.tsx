import { i18n } from '@lingui/core'
import { plural, t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Sparkline } from '@/components/sparkline/ui/sparkline'
import { Blank, QuietCount, QuietDuration } from '@/features/admin/frame'
import { formatAgo, formatShortDate } from '@/lib/dates/dates.formatters'
import { formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'
import { STATUS_LABELS } from '../constants/status-labels.constants'
import type { Member } from '../types/member.types'
import { LastNovel } from './last-novel'
import { MemberStatus } from './member-status'

const EXCERPT_SIZE = 10

function daysRead(member: Member): string {
  const days = member.recentDays.filter((time) => time > 0).length
  const totalDays = String(member.recentDays.length)

  return t`${plural(days, { one: '# day', other: '# days' })} of reading over ${totalDays}`
}

const presenceColumns = (): readonly Column<Member>[] => [
  {
    id: 'pseudo',
    label: t`Member`,
    cell: (member) => <span className='block max-w-[104px] truncate min-[1641px]:max-w-[220px]'>{member.pseudo}</span>,
    sortBy: (member) => member.pseudo,
  },
  {
    id: 'status',
    label: t`Status`,
    cell: (member) => <MemberStatus status={member.status} />,
    sortBy: (member) => i18n.t(STATUS_LABELS[member.status]),
  },
  {
    id: 'joinedAt',
    label: t`Signed up`,
    from: 'tablet',
    cell: (member) => formatShortDate(member.joinedAt),
    sortBy: (member) => Date.parse(member.joinedAt),
  },
  {
    id: 'lastSeenAt',
    label: t`Last visit`,
    from: 'phone',
    cell: (member) => formatAgo(member.lastSeenAt),
    sortBy: (member) => Date.parse(member.lastSeenAt),
  },
  {
    id: 'recentDays',
    label: t`Last 28 days`,
    from: 'phone',
    cell: (member) => <Sparkline label={daysRead(member)} values={member.recentDays} />,
  },
]

const readingColumns = (): readonly Column<Member>[] => [
  {
    id: 'readingDays',
    label: t`Reading days`,
    align: 'end',
    from: 'laptop',
    cell: (member) => <QuietCount value={member.readingDays} />,
    sortBy: (member) => member.readingDays,
  },
  {
    id: 'readingTime',
    label: t`Reading time`,
    align: 'end',
    cell: (member) => <QuietDuration milliseconds={member.readingTimeMs} />,
    sortBy: (member) => member.readingTimeMs,
  },
  {
    id: 'finishedChapters',
    label: t`Chapters`,
    align: 'end',
    from: 'tablet',
    cell: (member) => <QuietCount value={member.finishedChapters} />,
    sortBy: (member) => member.finishedChapters,
  },
  {
    id: 'libraryNovels',
    label: t`In library`,
    align: 'end',
    from: 'wide',
    cell: (member) => <QuietCount value={member.libraryNovels} />,
    sortBy: (member) => member.libraryNovels,
  },
  {
    id: 'lastNovel',
    label: t`Last novel`,
    cut: true,
    isApart: true,
    width: '16%',
    from: 'laptop',
    cell: (member) => <LastNovel member={member} />,
  },
]

const otherColumns = (): readonly Column<Member>[] => [
  {
    id: 'lastSource',
    label: t`Source`,
    from: 'desktop',
    cell: (member) =>
      member.lastSource === null ? (
        <Blank />
      ) : (
        <span className='block max-w-[78px] truncate min-[1641px]:max-w-none'>{formatSource(member.lastSource)}</span>
      ),
    sortBy: (member) => (member.lastSource === null ? null : formatSource(member.lastSource)),
  },
  {
    id: 'messages',
    label: t`Messages`,
    align: 'end',
    from: 'desktop',
    cell: (member) => <QuietCount value={member.messages} />,
    sortBy: (member) => member.messages,
  },
  {
    id: 'appVersion',
    label: t`Version`,
    align: 'end',
    from: 'desktop',
    cell: (member) => member.appVersion ?? <Blank />,
    sortBy: (member) => member.appVersion,
  },
]

interface MemberTableProps {
  members: readonly Member[]
  /** The first ones alone, without a pager. */
  isExcerpt?: boolean | undefined
}

/** Members with their reading of the period, each row leading to their page. */
export function MemberTable({ members, isExcerpt = false }: Readonly<MemberTableProps>) {
  return (
    <DataTable
      label={t`Members`}
      rows={members}
      rowKey={(member) => member.id}
      rowHref={(member) => paths.admin.member(member.id)}
      columns={[...presenceColumns(), ...readingColumns(), ...otherColumns()]}
      pageSize={isExcerpt ? EXCERPT_SIZE : undefined}
      isExcerpt={isExcerpt}
      empty={t`No members match these filters.`}
    />
  )
}
