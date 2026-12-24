import { Fragment } from 'react'
import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Meter } from '@/components/meter/ui/meter'
import { formatCount, shareOf } from '@/lib/format/numbers.formatters'
import { formatLanguages, formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'
import type { Sheet } from '../lib/sheets.mappers'

function SourceLinks({ sources }: Readonly<{ sources: readonly string[] }>) {
  return sources.map((source, index) => (
    <Fragment key={source}>
      {index > 0 && ' + '}
      <CellLink to={paths.admin.source(source)}>{formatSource(source)}</CellLink>
    </Fragment>
  ))
}

/** Beside a sheet that has some, a sheet without any is cut from the discussion. */
function Written({ count }: Readonly<{ count: number }>) {
  return count === 0 ? <span className='text-warning'>{t({ message: 'None', context: 'sheet' })}</span> : formatCount(count)
}

const discussionColumns = (): readonly Column<Sheet>[] => [
  { id: 'comments', label: t`Comments`, align: 'end', cell: (sheet) => <Written count={sheet.comments} /> },
  { id: 'reviews', label: t`Reviews`, align: 'end', from: 'phone', cell: (sheet) => <Written count={sheet.reviews} /> },
]

interface SheetTableProps {
  /** `Entries` for the sheets to merge, `Sources` for the editions of the only one. */
  label: string
  sheets: readonly Sheet[]
  /** Tells what each sheet holds of the discussion, which only matters when there are several. */
  hasDiscussion: boolean
}

/** Where a novel is read, source by source or sheet by sheet. */
export function SheetTable({ label, sheets, hasDiscussion }: Readonly<SheetTableProps>) {
  const readers = sheets.reduce((total, sheet) => total + sheet.readers, 0)

  return (
    <DataTable
      label={label}
      rows={sheets}
      rowKey={(sheet) => `${String(sheet.novelId)}/${sheet.sources.join()}/${sheet.languages.join()}`}
      empty={t`No source offers this.`}
      columns={[
        { id: 'sources', label: t`Source`, cell: (sheet) => <SourceLinks sources={sheet.sources} /> },
        {
          id: 'languages',
          label: t`Language`,
          from: 'phone',
          cell: (sheet) => <span className='text-muted-foreground'>{formatLanguages(sheet.languages)}</span>,
        },
        {
          id: 'readers',
          label: t`Readers`,
          align: 'end',
          cell: (sheet) => <b className='font-semibold'>{formatCount(sheet.readers)}</b>,
        },
        { id: 'meter', label: '', width: '30%', from: 'phone', cell: (sheet) => <Meter share={shareOf(sheet.readers, readers)} /> },
        ...(hasDiscussion ? discussionColumns() : []),
      ]}
    />
  )
}
