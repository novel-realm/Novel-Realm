import { t } from '@lingui/core/macro'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount } from '@/features/admin/frame'
import { ChangeCell } from '@/features/admin/metrics'
import type { ApiResponse } from '@/lib/api/api.call'
import { changeInPercent, formatCount, formatDuration, formatShare, shareOf } from '@/lib/format/numbers.formatters'
import { formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'

const EXCERPT_SIZE = 10

interface NovelTableProps {
  novels: ApiResponse<'/api/admin/insight/novels', 'get'>['novels']
  /** Every reader of the period, against which the share of a novel is told. */
  readers: number
  /** The first ones alone, without a pager. */
  isExcerpt?: boolean | undefined
}

/** The novels read in the period, each row leading to its page once the catalogue holds the novel. */
export function NovelTable({ novels, readers, isExcerpt = false }: Readonly<NovelTableProps>) {
  return (
    <DataTable
      label={t`Novels read`}
      rows={novels}
      rowKey={(novel) => novel.novelId ?? `${novel.sources.join()}/${novel.title}/${novel.author ?? ''}`}
      rowHref={(novel) => (novel.novelId === null ? null : paths.admin.novel(novel.novelId))}
      pageSize={isExcerpt ? EXCERPT_SIZE : undefined}
      isExcerpt={isExcerpt}
      empty={t`No novel for these filters.`}
      columns={[
        { id: 'title', label: t`Novel`, cut: true, width: '21%', cell: (novel) => novel.title, sortBy: (novel) => novel.title },
        {
          id: 'author',
          label: t`Author`,
          cut: true,
          width: '10%',
          from: 'wide',
          cell: (novel) => (novel.author === null ? <Blank /> : <span className='text-muted-foreground'>{novel.author}</span>),
        },
        {
          id: 'sources',
          label: t`Read on`,
          cut: true,
          width: '14%',
          from: 'desktop',
          cell: (novel) => <span className='text-muted-foreground'>{novel.sources.map(formatSource).join(', ')}</span>,
        },
        {
          id: 'readers',
          label: t`Readers`,
          align: 'end',
          cell: (novel) => <b className='font-semibold'>{formatCount(novel.readers)}</b>,
          sortBy: (novel) => novel.readers,
        },
        {
          id: 'meter',
          label: '',
          width: '14%',
          from: 'phone',
          cell: (novel) => <Meter share={shareOf(novel.readers, readers)} />,
        },
        { id: 'share', label: t`Share`, align: 'end', from: 'phone', cell: (novel) => formatShare(shareOf(novel.readers, readers)) },
        {
          id: 'change',
          label: t`Change`,
          align: 'end',
          from: 'tablet',
          cell: (novel) => <ChangeCell total={novel.readers} previous={novel.previousReaders} />,
          sortBy: (novel) => changeInPercent(novel.readers, novel.previousReaders),
        },
        {
          id: 'readingTime',
          label: t`Reading time`,
          align: 'end',
          cell: (novel) => formatDuration(novel.readingTimeMs),
          sortBy: (novel) => novel.readingTimeMs,
        },
        {
          id: 'timePerReader',
          label: t`Per reader`,
          align: 'end',
          from: 'laptop',
          cell: (novel) => formatDuration(shareOf(novel.readingTimeMs, novel.readers)),
          sortBy: (novel) => shareOf(novel.readingTimeMs, novel.readers),
        },
        {
          id: 'finishedChapters',
          label: t`Chapters finished`,
          align: 'end',
          from: 'tablet',
          cell: (novel) => <QuietCount value={novel.finishedChapters} />,
          sortBy: (novel) => novel.finishedChapters,
        },
        {
          id: 'comments',
          label: t`Comments`,
          align: 'end',
          from: 'laptop',
          cell: (novel) => <QuietCount value={novel.comments} />,
          sortBy: (novel) => novel.comments,
        },
        {
          id: 'reactions',
          label: t`Reactions`,
          align: 'end',
          from: 'wide',
          cell: (novel) => <QuietCount value={novel.reactions} />,
          sortBy: (novel) => novel.reactions,
        },
        {
          id: 'libraryMembers',
          label: t`In library`,
          align: 'end',
          from: 'laptop',
          cell: (novel) => <QuietCount value={novel.libraryMembers} />,
          sortBy: (novel) => novel.libraryMembers,
        },
      ]}
    />
  )
}
