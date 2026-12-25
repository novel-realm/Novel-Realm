import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount } from '@/features/admin/frame'
import type { ChapterInsightResponse } from '@/lib/api/schema'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { formatCount, shareOf } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

const EXCERPT_SIZE = 10

const novelColumn = (): Column<ChapterInsightResponse> => ({
  id: 'novel',
  label: t`Novel`,
  cut: true,
  width: '26%',
  cell: (row) => <CellLink to={paths.admin.novel(row.novelId)}>{row.novelTitle}</CellLink>,
  sortBy: (row) => row.novelTitle,
})

/** The API writes 0 for a chapter whose number it does not know. */
const chapterColumn = (): Column<ChapterInsightResponse> => ({
  id: 'chapter',
  label: t`Chapter`,
  cell: (row) => (row.chapter === 0 ? <Blank /> : <b className='font-semibold'>{formatCount(row.chapter)}</b>),
  sortBy: (row) => (row.chapter === 0 ? null : row.chapter),
})

const commentsOf = (row: ChapterInsightResponse) => row.passageComments + row.chapterComments

interface ChapterTableProps {
  chapters: readonly ChapterInsightResponse[]
  /** On the page of a novel, its title says nothing. */
  hasNovel?: boolean | undefined
  isExcerpt?: boolean | undefined
}

/** The chapters members talked about in the period, and what each drew. */
export function ChapterTable({ chapters, hasNovel = true, isExcerpt = false }: Readonly<ChapterTableProps>) {
  const mostComments = Math.max(...chapters.map(commentsOf))

  return (
    <DataTable
      label={t`Commented chapters`}
      rows={chapters}
      rowKey={(row) => row.chapterId}
      pageSize={isExcerpt ? EXCERPT_SIZE : undefined}
      isExcerpt={isExcerpt}
      empty={t`Nobody commented over the period.`}
      columns={[
        ...(hasNovel ? [novelColumn(), { ...chapterColumn(), align: 'end' } as const] : [chapterColumn()]),
        {
          id: 'comments',
          label: t`Comments`,
          align: 'end',
          cell: (row) => <QuietCount value={commentsOf(row)} />,
          sortBy: commentsOf,
        },
        { id: 'meter', label: '', width: '14%', from: 'phone', cell: (row) => <Meter share={shareOf(commentsOf(row), mostComments)} /> },
        {
          id: 'passageComments',
          label: t`On a passage`,
          align: 'end',
          from: 'tablet',
          cell: (row) => <QuietCount value={row.passageComments} />,
          sortBy: (row) => row.passageComments,
        },
        {
          id: 'chapterComments',
          label: t`At the end of a chapter`,
          align: 'end',
          from: 'laptop',
          cell: (row) => <QuietCount value={row.chapterComments} />,
          sortBy: (row) => row.chapterComments,
        },
        {
          id: 'reactions',
          label: t`Reactions`,
          align: 'end',
          cell: (row) => <QuietCount value={row.reactions} />,
          sortBy: (row) => row.reactions,
        },
        {
          id: 'quotes',
          label: t`Quotes`,
          align: 'end',
          from: 'tablet',
          cell: (row) => <QuietCount value={row.quotes} />,
          sortBy: (row) => row.quotes,
        },
        {
          id: 'spoilers',
          label: t`Marked as spoiler`,
          align: 'end',
          from: 'laptop',
          cell: (row) => <QuietCount value={row.spoilers} />,
          sortBy: (row) => row.spoilers,
        },
        {
          id: 'members',
          label: t`Members`,
          align: 'end',
          from: 'phone',
          cell: (row) => formatCount(row.members),
          sortBy: (row) => row.members,
        },
        {
          id: 'lastAt',
          label: t`Latest`,
          align: 'end',
          from: 'phone',
          cell: (row) => formatAgo(row.lastAt),
          sortBy: (row) => Date.parse(row.lastAt),
        },
      ]}
    />
  )
}
