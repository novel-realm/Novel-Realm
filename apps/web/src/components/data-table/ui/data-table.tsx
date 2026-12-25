import { useState } from 'react'
import { cn } from '@/lib/styling/class-names'
import { useFittingRows } from '../hooks/use-fitting-rows'
import { pageOf } from '../lib/pages.helpers'
import { nextSorting, sortRows } from '../lib/sorting.helpers'
import type { Column, Sorting } from '../types/data-table.types'
import { TableHead } from './table-head'
import { TablePager } from './table-pager'
import { TableRow } from './table-row'

const UNMEASURED = 20

interface DataTableProps<Row> {
  /** What the table lists, for screen readers. */
  label: string
  columns: readonly Column<Row>[]
  /** In the order they show until a column is sorted. */
  rows: readonly Row[]
  rowKey: (row: Row) => string | number
  /** Where a row leads; null for a row without a page. */
  rowHref?: ((row: Row) => string | null) | undefined
  /** What the page of a row reads with its address, such as the segment of a list. */
  rowState?: ((row: Row) => unknown) | undefined
  empty: string
  /** The rows of a page: by default, as many as fill the screen without a scroll. */
  pageSize?: number | undefined
  /** Shows the first page alone, without a pager, where a link beside the table leads to the whole. */
  isExcerpt?: boolean | undefined
  /** A short list inside a section: no ground under the names, no margin at the edges. */
  isPlain?: boolean | undefined
  hasHead?: boolean | undefined
}

/** A dense table over the full width: sortable, in pages, its rows leading somewhere when they have a page. */
export function DataTable<Row>({
  label,
  columns,
  rows,
  rowKey,
  rowHref,
  rowState,
  empty,
  pageSize,
  isExcerpt = false,
  isPlain = false,
  hasHead = true,
}: Readonly<DataTableProps<Row>>) {
  const [sorting, setSorting] = useState<Sorting | null>(null)
  const [askedPage, setAskedPage] = useState(0)

  const { ref, rows: fittingSize } = useFittingRows()
  const size = pageSize ?? fittingSize ?? UNMEASURED
  const { page, shown } = pageOf(sortRows(rows, columns, sorting), askedPage, size)

  const sort = (column: Column<Row>) => {
    setSorting(nextSorting(column, sorting))
    setAskedPage(0)
  }

  return (
    <div ref={ref}>
      {rows.length === 0 ? (
        <p className='py-[34px] text-muted-foreground'>{empty}</p>
      ) : (
        <table aria-label={label} className={cn('w-full border-collapse', !hasHead && 'border-t')}>
          {hasHead && <TableHead columns={columns} sorting={sorting} onSort={sort} isPlain={isPlain} hasLinks={rowHref !== undefined} />}
          <tbody>
            {shown.map((row) => (
              <TableRow key={rowKey(row)} row={row} columns={columns} href={rowHref?.(row)} state={rowState?.(row)} isPlain={isPlain} />
            ))}
          </tbody>
        </table>
      )}
      {!isExcerpt && rows.length > size && <TablePager page={page} pageSize={size} total={rows.length} onPage={setAskedPage} />}
    </div>
  )
}
