import type { ReactNode } from 'react'
import { Link } from 'react-router'

interface TextLinkProps {
  to: string
  /** What the page it leads to reads with its address, such as the segment of a list. */
  state?: unknown
  children: ReactNode
}

/** A link in the text of a page, such as « Tous les romans » beside an excerpt. */
export function TextLink({ to, state, children }: Readonly<TextLinkProps>) {
  return (
    <Link to={to} state={state} className='relative z-1 font-medium whitespace-nowrap text-primary underline-offset-[3px] hover:underline'>
      {children}
    </Link>
  )
}
