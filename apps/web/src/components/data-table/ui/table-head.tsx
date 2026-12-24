import { cn } from '@/lib/styling/class-names'
import { FLOOR_CLASSES } from '../constants/data-table.constants'
import type { Column, Sorting } from '../types/data-table.types'

interface TableHeadProps<Row> {
  columns: readonly Column<Row>[]
  sorting: Sorting | null
  onSort: (column: Column<Row>) => void
  isPlain: boolean
  hasLinks: boolean
}

const ARROWS = { ascending: ' ↑', descending: ' ↓' } as const

/** The names of the columns; those that sort are buttons. */
export function TableHead<Row>({ columns, sorting, onSort, isPlain, hasLinks }: Readonly<TableHeadProps<Row>>) {
  return (
    <thead>
      <tr className={cn('h-[35px] border-b text-[13px] text-muted-foreground', !isPlain && 'bg-muted')}>
        {columns.map((column) => {
          const direction = sorting?.column === column.id ? sorting.direction : undefined

          return (
            <th
              key={column.id}
              scope='col'
              aria-sort={direction}
              style={{ width: column.width }}
              className={cn(
                'px-[9px] text-start font-normal whitespace-nowrap',
                column.align === 'end' && 'text-end',
                column.cut === true && 'max-[680px]:first:w-[52%]!',
                column.isApart === true && 'pl-[30px]',
                column.from !== undefined && FLOOR_CLASSES[column.from],
                isPlain && 'pl-0 last:pr-0',
              )}
            >
              {column.sortBy === undefined ? (
                column.label
              ) : (
                <button
                  type='button'
                  onClick={() => {
                    onSort(column)
                  }}
                  className={cn('hover:text-foreground', direction !== undefined && 'font-medium text-foreground')}
                >
                  {column.label}
                  {direction !== undefined && <span aria-hidden='true'>{ARROWS[direction]}</span>}
                </button>
              )}
            </th>
          )
        })}
        {hasLinks && <th aria-hidden='true' className='w-[30px]' />}
      </tr>
    </thead>
  )
}
