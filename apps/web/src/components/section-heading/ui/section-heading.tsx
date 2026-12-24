import type { ReactNode } from 'react'

interface SectionHeadingProps {
  title: string
  /** At the end of the line: a link, a note. */
  children?: ReactNode
}

export function SectionHeading({ title, children }: Readonly<SectionHeadingProps>) {
  return (
    <div className='flex min-h-[50px] items-center justify-between gap-4'>
      <h2 className='text-[15px] font-semibold tracking-[-0.02em]'>{title}</h2>
      {children}
    </div>
  )
}
