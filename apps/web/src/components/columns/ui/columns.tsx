import type { ReactNode } from 'react'
import { cn } from '@/lib/styling/class-names'

const LAYOUTS = {
  aside: 'grid-cols-[minmax(0,1fr)_clamp(336px,25vw,420px)]',
  halves: 'grid-cols-2',
} as const

interface ColumnsProps {
  /** `aside` for a chart beside short lists, `halves` for two lists of the same weight. */
  layout: keyof typeof LAYOUTS
  start: ReactNode
  end: ReactNode
}

/** Two parts of a page side by side with a line between them, one above the other once the screen is narrow. */
export function Columns({ layout, start, end }: Readonly<ColumnsProps>) {
  return (
    <div className={cn('grid max-[1180px]:grid-cols-1', LAYOUTS[layout])}>
      <div className='min-w-0'>{start}</div>
      <div className='ml-[clamp(18px,1.7vw,32px)] min-w-0 border-l pl-[clamp(18px,1.7vw,32px)] max-[1180px]:ml-0 max-[1180px]:border-t max-[1180px]:border-l-0 max-[1180px]:pl-0'>
        {end}
      </div>
    </div>
  )
}
