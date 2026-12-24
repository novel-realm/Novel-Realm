import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { QuietCount } from '@/features/admin/frame'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

type DiscussedNovel = ApiResponse<'/api/admin/insight/discussions', 'get'>['novels'][number]

/** The columns, for a meter that measures each novel against the most discussed one. */
const columnsFor = (highest: number): readonly Column<DiscussedNovel>[] => [
  { id: 'title', label: t`Novel`, cut: true, width: '34%', cell: (novel) => novel.title, sortBy: (novel) => novel.title },
  {
    id: 'comments',
    label: t`Comments`,
    align: 'end',
    cell: (novel) => <b className='font-semibold'>{formatCount(novel.comments)}</b>,
    sortBy: (novel) => novel.comments,
  },
  { id: 'meter', label: '', width: '14%', from: 'phone', cell: (novel) => <Meter share={novel.comments / highest} /> },
  { id: 'members', label: t`Members`, align: 'end', cell: (novel) => formatCount(novel.members), sortBy: (novel) => novel.members },
  {
    id: 'passages',
    label: t`Passages`,
    align: 'end',
    from: 'tablet',
    cell: (novel) => <QuietCount value={novel.passageComments} />,
    sortBy: (novel) => novel.passageComments,
  },
  {
    id: 'chapters',
    label: t`Chapters`,
    align: 'end',
    from: 'tablet',
    cell: (novel) => <QuietCount value={novel.chapterComments} />,
    sortBy: (novel) => novel.chapterComments,
  },
  {
    id: 'reviews',
    label: t`Reviews`,
    align: 'end',
    from: 'tablet',
    cell: (novel) => <QuietCount value={novel.reviews} />,
    sortBy: (novel) => novel.reviews,
  },
]

/** The novels people wrote about, the most discussed first. */
export function DiscussedNovels({ novels }: Readonly<{ novels: readonly DiscussedNovel[] }>) {
  return (
    <DataTable
      label={t`Discussed novels`}
      rows={novels}
      rowKey={(novel) => novel.novelId}
      rowHref={(novel) => paths.admin.novel(novel.novelId)}
      columns={columnsFor(Math.max(...novels.map((novel) => novel.comments), 1))}
      empty={t`No one commented during this period.`}
    />
  )
}
