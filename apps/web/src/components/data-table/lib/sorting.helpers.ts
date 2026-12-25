import { i18n } from '@lingui/core'
import type { Column, Sorting } from '../types/data-table.types'

function compare(one: number | string, other: number | string): number {
  if (typeof one === 'number' && typeof other === 'number') return one - other

  // By number, so that version 1.9 comes before 1.13.
  return String(one).localeCompare(String(other), i18n.locale, { numeric: true })
}

/** The rows in the order asked for; those without a value come last in both directions. */
export function sortRows<Row>(rows: readonly Row[], columns: readonly Column<Row>[], sorting: Sorting | null): readonly Row[] {
  const sortBy = columns.find((column) => column.id === sorting?.column)?.sortBy

  if (sorting === null || sortBy === undefined) return rows

  const sign = sorting.direction === 'ascending' ? 1 : -1

  return rows.toSorted((one, other) => {
    const left = sortBy(one)
    const right = sortBy(other)

    if (left === null || right === null) return Number(left === null) - Number(right === null)

    return compare(left, right) * sign
  })
}

/** The first click sorts numbers from the greatest and words from A; the next one turns the order round. */
export function nextSorting<Row>(column: Column<Row>, sorting: Sorting | null): Sorting {
  if (sorting?.column === column.id) {
    return { column: column.id, direction: sorting.direction === 'ascending' ? 'descending' : 'ascending' }
  }

  return { column: column.id, direction: column.align === 'end' ? 'descending' : 'ascending' }
}
