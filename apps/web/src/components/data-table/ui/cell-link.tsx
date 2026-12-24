import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** The link of a cell, in a table whose rows lead nowhere as a whole. On a phone it takes the height of its row. */
export function CellLink({ to, children }: Readonly<{ to: string; children: ReactNode }>) {
  return (
    <Link to={to} className='font-medium underline-offset-[3px] hover:underline max-[680px]:py-3'>
      {children}
    </Link>
  )
}
