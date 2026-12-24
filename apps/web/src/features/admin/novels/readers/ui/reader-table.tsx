import { t } from '@lingui/core/macro'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount, QuietDuration } from '@/features/admin/frame'
import type { NovelReaderResponse } from '@/lib/api/schema'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { formatCount, formatShare, shareOf } from '@/lib/format/numbers.formatters'
import { formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'

interface ReaderTableProps {
  readers: readonly NovelReaderResponse[]
  /** How many chapters the novel has. */
  chapters: number
}

/** The members who opened a novel, and how far each went. */
export function ReaderTable({ readers, chapters }: Readonly<ReaderTableProps>) {
  // A source may number its chapters past the edition the catalogue counts. A 0 is a chapter nobody knows the number of.
  const progressOf = ({ chapter }: NovelReaderResponse) => Math.min(1, shareOf(chapter, chapters))

  return (
    <DataTable
      label={t`Readers`}
      rows={readers}
      rowKey={(reader) => reader.memberId}
      rowHref={(reader) => paths.admin.member(reader.memberId)}
      empty={t`Nobody has opened it yet, or their profile is private.`}
      columns={[
        { id: 'pseudo', label: t`Member`, cell: (reader) => reader.pseudo, sortBy: (reader) => reader.pseudo },
        {
          id: 'source',
          label: t`Source`,
          from: 'tablet',
          cell: (reader) => formatSource(reader.source),
          sortBy: (reader) => formatSource(reader.source),
        },
        {
          id: 'chapter',
          label: t`Chapter`,
          align: 'end',
          cell: (reader) => (reader.chapter === 0 ? <Blank /> : <b className='font-semibold'>{formatCount(reader.chapter)}</b>),
          sortBy: (reader) => reader.chapter,
        },
        { id: 'meter', label: '', width: '14%', from: 'phone', cell: (reader) => <Meter share={progressOf(reader)} /> },
        {
          id: 'progress',
          label: t`Progress`,
          align: 'end',
          from: 'phone',
          cell: (reader) => (progressOf(reader) === 0 ? <Blank /> : formatShare(progressOf(reader))),
        },
        {
          id: 'readingTime',
          label: t`Reading time`,
          align: 'end',
          cell: (reader) => <QuietDuration milliseconds={reader.readingTimeMs} />,
          sortBy: (reader) => reader.readingTimeMs,
        },
        {
          id: 'readingDays',
          label: t`Reading days`,
          align: 'end',
          from: 'tablet',
          cell: (reader) => <QuietCount value={reader.readingDays} />,
          sortBy: (reader) => reader.readingDays,
        },
        {
          id: 'comments',
          label: t`Comments`,
          align: 'end',
          from: 'tablet',
          cell: (reader) => <QuietCount value={reader.comments} />,
          sortBy: (reader) => reader.comments,
        },
        {
          id: 'kept',
          label: t`In library`,
          align: 'end',
          from: 'laptop',
          cell: (reader) => (reader.kept ? t`Yes` : <span className='text-muted-foreground'>{t`No`}</span>),
          sortBy: (reader) => Number(reader.kept),
        },
        {
          id: 'lastReadAt',
          label: t`Last read`,
          align: 'end',
          from: 'phone',
          cell: (reader) =>
            reader.lastReadAt === null ? <span className='text-muted-foreground'>{t`Imported`}</span> : formatAgo(reader.lastReadAt),
          sortBy: (reader) => (reader.lastReadAt === null ? null : Date.parse(reader.lastReadAt)),
        },
      ]}
    />
  )
}
