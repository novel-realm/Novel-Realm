import { t } from '@lingui/core/macro'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount, QuietDuration } from '@/features/admin/frame'
import { ChangeCell } from '@/features/admin/metrics'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { changeInPercent, formatCount, formatShare, shareOf } from '@/lib/format/numbers.formatters'
import { formatLanguages, formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'

interface SourceTableProps {
  sources: ApiResponse<'/api/admin/insight/sources', 'get'>['sources']
  readers: number
}

/** The sources side by side, each row leading to the novels read from it. */
export function SourceTable({ sources, readers }: Readonly<SourceTableProps>) {
  return (
    <DataTable
      label={t`Sources`}
      rows={sources}
      rowKey={(row) => row.source}
      rowHref={(row) => paths.admin.source(row.source)}
      empty={t`No source.`}
      columns={[
        { id: 'source', label: t`Source`, cell: (row) => formatSource(row.source), sortBy: (row) => formatSource(row.source) },
        {
          id: 'languages',
          label: t`Language`,
          cut: true,
          width: '13%',
          from: 'tablet',
          cell: (row) =>
            row.languages.length === 0 ? <Blank /> : <span className='text-muted-foreground'>{formatLanguages(row.languages)}</span>,
        },
        {
          id: 'readers',
          label: t`Readers`,
          align: 'end',
          cell: (row) => <b className='font-semibold'>{formatCount(row.readers.total)}</b>,
          sortBy: (row) => row.readers.total,
        },
        { id: 'meter', label: '', width: '14%', from: 'phone', cell: (row) => <Meter share={shareOf(row.readers.total, readers)} /> },
        { id: 'share', label: t`Share`, align: 'end', from: 'phone', cell: (row) => formatShare(shareOf(row.readers.total, readers)) },
        {
          id: 'change',
          label: t`Change`,
          align: 'end',
          from: 'laptop',
          cell: (row) => <ChangeCell total={row.readers.total} previous={row.readers.previousTotal} />,
          sortBy: (row) => changeInPercent(row.readers.total, row.readers.previousTotal),
        },
        {
          id: 'readingTime',
          label: t`Reading time`,
          align: 'end',
          cell: (row) => <QuietDuration milliseconds={row.readingTimeMs} />,
          sortBy: (row) => row.readingTimeMs,
        },
        {
          id: 'finishedChapters',
          label: t`Chapters finished`,
          align: 'end',
          from: 'tablet',
          cell: (row) => <QuietCount value={row.finishedChapters} />,
          sortBy: (row) => row.finishedChapters,
        },
        {
          id: 'novelsRead',
          label: t`Novels read`,
          align: 'end',
          from: 'laptop',
          cell: (row) => <QuietCount value={row.novelsRead} />,
          sortBy: (row) => row.novelsRead,
        },
        {
          id: 'libraryNovels',
          label: t`In library`,
          align: 'end',
          from: 'laptop',
          cell: (row) => <QuietCount value={row.libraryNovels} />,
          sortBy: (row) => row.libraryNovels,
        },
        {
          id: 'catalogueNovels',
          label: t`In catalogue`,
          align: 'end',
          from: 'desktop',
          cell: (row) => <QuietCount value={row.catalogueNovels} />,
          sortBy: (row) => row.catalogueNovels,
        },
        {
          id: 'addedLastWeek',
          label: t`Added in 7 days`,
          align: 'end',
          from: 'desktop',
          cell: (row) => <QuietCount value={row.addedLastWeek} />,
          sortBy: (row) => row.addedLastWeek,
        },
        {
          id: 'lastAddedAt',
          label: t`Last added`,
          align: 'end',
          from: 'wide',
          cell: (row) => (row.lastAddedAt === null ? <Blank /> : formatAgo(row.lastAddedAt)),
          sortBy: (row) => (row.lastAddedAt === null ? null : Date.parse(row.lastAddedAt)),
        },
      ]}
    />
  )
}
