import type { ReactNode } from 'react'

/** The narrowest screen a column still shows on, narrow first; a column without one always shows. */
export type ColumnFloor = 'phone' | 'tablet' | 'laptop' | 'desktop' | 'wide'

export interface Column<Row> {
  id: string
  /** Empty for a column that needs none, such as a meter. */
  label: string
  cell: (row: Row) => ReactNode
  /** Makes the column sortable. A null sorts last, whichever way the column is sorted. */
  sortBy?: (row: Row) => number | string | null
  /** Numbers stand at the end, so that their digits line up. */
  align?: 'end'
  /** Cuts a long text instead of widening the table; it needs a width. */
  cut?: boolean
  width?: string
  /** Keeps a column of words away from the numbers that end just before it. */
  isApart?: boolean
  from?: ColumnFloor
}

export interface Sorting {
  column: string
  direction: 'ascending' | 'descending'
}
