import { ArrowRight01Icon } from '@hugeicons/core-free-icons'
import { Link } from 'react-router'
import { Icon } from '@/components/icon/ui/icon'
import { cn } from '@/lib/styling/class-names'
import { FLOOR_CLASSES } from '../constants/data-table.constants'
import type { Column } from '../types/data-table.types'

interface TableRowProps<Row> {
  row: Row
  columns: readonly Column<Row>[]
  /** Where the whole row leads; null for a row without a page, undefined for a table without links. */
  href: string | null | undefined
  state?: unknown
  isPlain: boolean
}

/** A row. The link of its first cell covers it whole; another link or button of the row stands above, with `relative z-1`. */
export function TableRow<Row>({ row, columns, href, state, isPlain }: Readonly<TableRowProps<Row>>) {
  const isLink = typeof href === 'string'

  return (
    <tr className={cn('group relative h-[38px] border-b max-[680px]:h-11', isLink && 'hover:bg-muted')}>
      {columns.map((column, index) => (
        <td
          key={column.id}
          className={cn(
            'px-[9px] py-[5px] whitespace-nowrap',
            column.align === 'end' && 'text-end',
            column.cut === true && 'max-w-0 truncate',
            column.isApart === true && 'pl-[30px]',
            column.from !== undefined && FLOOR_CLASSES[column.from],
            isPlain && 'pl-0 last:pr-0',
          )}
        >
          {index === 0 && isLink ? (
            <Link to={href} state={state} className='font-medium outline-offset-[-2px] after:absolute after:inset-0'>
              {column.cell(row)}
            </Link>
          ) : (
            column.cell(row)
          )}
        </td>
      ))}
      {href !== undefined && (
        <td className={cn('w-[30px] pr-1.5 text-end text-muted-foreground', isPlain && 'pr-0')}>
          {isLink && <Icon icon={ArrowRight01Icon} size={14} className='inline' />}
        </td>
      )}
    </tr>
  )
}
