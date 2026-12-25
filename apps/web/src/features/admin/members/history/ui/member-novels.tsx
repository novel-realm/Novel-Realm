import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount, QuietDuration } from '@/features/admin/frame'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'
import { formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'
import type { MemberDetail } from '../../detail/types/member-detail.types'

type MemberNovel = MemberDetail['novels'][number]

/** How far a member is in a novel, between 0 and 1; null when the chapter or the length of the novel is unknown. */
function progressOf({ chapter, chapters }: MemberNovel): number | null {
  return chapter === 0 || chapters === 0 ? null : Math.min(1, chapter / chapters)
}

function Reached({ novel }: Readonly<{ novel: MemberNovel }>) {
  if (novel.chapter === 0) return <Blank />

  const chapters = formatCount(novel.chapters)

  return (
    <>
      <b className='font-semibold'>{formatCount(novel.chapter)}</b>
      {novel.chapters > 0 && <span className='text-muted-foreground'> {t`of ${chapters}`}</span>}
    </>
  )
}

function Progress({ share }: Readonly<{ share: number | null }>) {
  return share === null ? <Blank /> : formatShare(share)
}

function ProgressMeter({ share }: Readonly<{ share: number | null }>) {
  return share !== null && <Meter share={share} />
}

const novelColumns = (): readonly Column<MemberNovel>[] => [
  {
    id: 'title',
    label: t`Novel`,
    cut: true,
    width: '32%',
    cell: (novel) => novel.title ?? <span className='text-muted-foreground'>{t`Hidden title`}</span>,
  },
  { id: 'source', label: t`Source`, from: 'laptop', cell: (novel) => formatSource(novel.source) },
  {
    id: 'kept',
    label: t`In library`,
    from: 'laptop',
    cell: (novel) => (novel.kept ? t`Yes` : <span className='text-muted-foreground'>{t`No`}</span>),
  },
  { id: 'chapter', label: t`Chapter`, align: 'end', cell: (novel) => <Reached novel={novel} />, sortBy: (novel) => novel.chapter },
  { id: 'meter', label: '', width: '14%', from: 'phone', cell: (novel) => <ProgressMeter share={progressOf(novel)} /> },
  {
    id: 'progress',
    label: t`Progress`,
    align: 'end',
    from: 'phone',
    cell: (novel) => <Progress share={progressOf(novel)} />,
    sortBy: progressOf,
  },
]

const readingColumns = (): readonly Column<MemberNovel>[] => [
  {
    id: 'readingDays',
    label: t`Reading days`,
    align: 'end',
    from: 'tablet',
    cell: (novel) => <QuietCount value={novel.readingDays} />,
    sortBy: (novel) => novel.readingDays,
  },
  {
    id: 'readingTime',
    label: t`Reading time`,
    align: 'end',
    from: 'phone',
    cell: (novel) => <QuietDuration milliseconds={novel.readingTimeMs} />,
    sortBy: (novel) => novel.readingTimeMs,
  },
  {
    id: 'timePerDay',
    label: t`Per day read`,
    align: 'end',
    from: 'tablet',
    cell: (novel) => <QuietDuration milliseconds={novel.readingDays === 0 ? 0 : novel.readingTimeMs / novel.readingDays} />,
  },
  {
    id: 'lastReadAt',
    label: t`Last read`,
    align: 'end',
    from: 'phone',
    cell: (novel) =>
      novel.lastReadAt === null ? <span className='text-muted-foreground'>{t`Imported`}</span> : formatAgo(novel.lastReadAt),
    sortBy: (novel) => (novel.lastReadAt === null ? null : Date.parse(novel.lastReadAt)),
  },
]

function hrefOf({ novelId, title }: MemberNovel): string | null {
  return novelId === null || title === null ? null : paths.admin.novel(novelId)
}

/** The novels a member opened or imported. */
export function MemberNovels({ novels }: Readonly<{ novels: readonly MemberNovel[] }>) {
  return (
    <DataTable
      label={t`Member novels`}
      rows={novels}
      // On a private profile nothing else tells two novels apart: neither an id nor a title.
      rowKey={(novel) => novels.indexOf(novel)}
      rowHref={novels.some((novel) => hrefOf(novel) !== null) ? hrefOf : undefined}
      columns={[...novelColumns(), ...readingColumns()]}
      empty={t`No novels opened.`}
    />
  )
}
