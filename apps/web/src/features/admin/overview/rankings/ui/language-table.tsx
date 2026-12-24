import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { Blank, QuietCount, QuietDuration } from '@/features/admin/frame'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatCount, formatDuration, formatShare } from '@/lib/format/numbers.formatters'
import { formatLanguage } from '@/lib/format/sources.formatters'

type LanguageInsight = ApiResponse<'/api/admin/insight/overview', 'get'>['languages'][number]

export interface LanguageTableProps {
  languages: readonly LanguageInsight[]
}

/** With its share of the members seen in the period. */
type LanguageRow = LanguageInsight & { share: number }

const languageColumns = (): readonly Column<LanguageRow>[] => [
  {
    id: 'language',
    label: t`Language`,
    cell: (row) => <span className='font-medium'>{formatLanguage(row.language)}</span>,
    sortBy: (row) => formatLanguage(row.language),
  },
  {
    id: 'activeMembers',
    label: t`Active members`,
    align: 'end',
    cell: (row) => <span className='font-semibold'>{formatCount(row.activeMembers)}</span>,
    sortBy: (row) => row.activeMembers,
  },
  { id: 'meter', label: '', from: 'phone', width: '14%', cell: (row) => <Meter share={row.share} /> },
  { id: 'share', label: t`Share`, align: 'end', from: 'phone', cell: (row) => formatShare(row.share) },
]

const activityColumns = (): readonly Column<LanguageRow>[] => [
  {
    id: 'newMembers',
    label: t({ message: 'New', context: 'member segment' }),
    align: 'end',
    from: 'tablet',
    cell: (row) => <QuietCount value={row.newMembers} />,
    sortBy: (row) => row.newMembers,
  },
  {
    id: 'readers',
    label: t`Readers`,
    align: 'end',
    from: 'tablet',
    cell: (row) => <QuietCount value={row.readers} />,
    sortBy: (row) => row.readers,
  },
  {
    id: 'readingTime',
    label: t`Reading time`,
    align: 'end',
    cell: (row) => <QuietDuration milliseconds={row.readingTimeMs} />,
    sortBy: (row) => row.readingTimeMs,
  },
  {
    id: 'timePerReader',
    label: t`Per reader`,
    align: 'end',
    from: 'phone',
    cell: (row) => (row.readers === 0 ? <Blank /> : formatDuration(row.readingTimeMs / row.readers)),
    sortBy: (row) => (row.readers === 0 ? null : row.readingTimeMs / row.readers),
  },
  {
    id: 'finishedChapters',
    label: t`Chapters finished`,
    align: 'end',
    from: 'laptop',
    cell: (row) => <QuietCount value={row.finishedChapters} />,
    sortBy: (row) => row.finishedChapters,
  },
  {
    id: 'messages',
    label: t`Messages`,
    align: 'end',
    from: 'laptop',
    cell: (row) => <QuietCount value={row.messages} />,
    sortBy: (row) => row.messages,
  },
]

/** The members seen in the period by the language of their account. */
export function LanguageTable({ languages }: Readonly<LanguageTableProps>) {
  const everyone = languages.reduce((total, { activeMembers }) => total + activeMembers, 0)

  return (
    <DataTable
      label={t`Languages`}
      rows={languages.map((language) => ({ ...language, share: language.activeMembers / Math.max(1, everyone) }))}
      rowKey={(row) => row.language ?? ''}
      columns={[...languageColumns(), ...activityColumns()]}
      empty={t`No one in this period.`}
    />
  )
}
