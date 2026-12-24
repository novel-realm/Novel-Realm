import type { ColumnFloor } from '../types/data-table.types'

/** The classes that hide a column under its narrowest screen. */
export const FLOOR_CLASSES: Readonly<Record<ColumnFloor, string>> = {
  phone: 'max-[680px]:hidden',
  tablet: 'max-[900px]:hidden',
  laptop: 'max-[1180px]:hidden',
  desktop: 'max-[1340px]:hidden',
  wide: 'max-[1640px]:hidden',
}
