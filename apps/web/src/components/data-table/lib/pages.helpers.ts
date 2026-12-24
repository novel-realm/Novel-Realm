/** What the part of the page that scrolls has for a list. */
interface Room {
  /** From the top of the page to the top of the list, wherever the page is scrolled. */
  above: number
  height: number
  isPhone: boolean
}

/** What stands around the rows of a table: its head, its pager and the margin under them. */
const AROUND = 100

const ROW = { wide: 38, phone: 44 } as const

const FEWEST = 5

/** The most the API gives at a time. */
const MOST = 50

/**
 * How many rows fill the screen under what stands above the list, so that the page does not scroll. A list that starts too
 * low for a few rows fills a screen of its own instead.
 */
export function fittingRows({ above, height, isPhone }: Room): number {
  const rowHeight = isPhone ? ROW.phone : ROW.wide
  const rowsIn = (space: number) => Math.floor((space - AROUND) / rowHeight)
  const rows = rowsIn(height - above)

  return Math.min(MOST, Math.max(FEWEST, rows < FEWEST ? rowsIn(height) : rows))
}

/** The rows of a page, from 0. A filter or a taller screen may leave fewer pages than the one asked for. */
export function pageOf<Row>(rows: readonly Row[], asked: number, size: number) {
  const page = Math.max(0, Math.min(asked, Math.ceil(rows.length / size) - 1))

  return { page, shown: rows.slice(page * size, (page + 1) * size) }
}
