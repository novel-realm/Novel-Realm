import type { ReactNode } from 'react'
import { NavLink } from 'react-router'

/** One of the pages of a subject, in the `tabs` of `AdminPage`. */
export function HeaderTab({ to, children }: Readonly<{ to: string; children: ReactNode }>) {
  return (
    <NavLink
      to={to}
      end
      className='flex items-center border-b-2 border-transparent whitespace-nowrap text-muted-foreground hover:text-foreground aria-[current=page]:border-primary aria-[current=page]:font-medium aria-[current=page]:text-foreground max-[680px]:h-[42px]'
    >
      {children}
    </NavLink>
  )
}
