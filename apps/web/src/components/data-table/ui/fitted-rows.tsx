import type { ReactNode } from 'react'
import { useFittingRows } from '../hooks/use-fitting-rows'

/** Tells a list the API gives by pages how many rows fill the screen, before it asks for the first one. */
export function FittedRows({ children }: Readonly<{ children: (rows: number) => ReactNode }>) {
  const { ref, rows } = useFittingRows()

  return <div ref={ref}>{rows !== null && children(rows)}</div>
}
