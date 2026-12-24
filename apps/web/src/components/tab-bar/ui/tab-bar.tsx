import type { ReactNode } from 'react'
import { cn } from '@/lib/styling/class-names'
import { formatCount } from '@/lib/format/numbers.formatters'

export interface Tab<Id extends string> {
  id: Id
  label: string
  count?: number | undefined
}

interface TabBarProps<Id extends string> {
  /** What the tabs choose, for screen readers. */
  label: string
  tabs: readonly Tab<Id>[]
  value: Id
  onChange: (id: Id) => void
  /** At the end of the bar: a link, a search field, a note. */
  children?: ReactNode
}

/** Underlined tabs over the table they switch. */
export function TabBar<Id extends string>({ label, tabs, value, onChange, children }: Readonly<TabBarProps<Id>>) {
  return (
    <div className='flex min-h-[46px] flex-wrap items-stretch justify-between gap-x-6 border-b'>
      <div role='group' aria-label={label} className='flex flex-wrap items-stretch gap-x-6 max-[680px]:gap-x-5'>
        {tabs.map((tab) => (
          <button
            key={tab.id}
            type='button'
            aria-pressed={tab.id === value}
            onClick={() => {
              onChange(tab.id)
            }}
            className={cn(
              '-mb-px min-h-[42px] border-b-2 border-transparent whitespace-nowrap text-muted-foreground hover:text-foreground',
              'aria-pressed:border-primary aria-pressed:font-medium aria-pressed:text-foreground',
            )}
          >
            {tab.label}
            {tab.count !== undefined && <span className='ml-[5px] font-normal text-muted-foreground'>{formatCount(tab.count)}</span>}
          </button>
        ))}
      </div>
      {children !== undefined && <div className='flex items-center gap-3.5 max-[680px]:w-full max-[680px]:pb-2.5'>{children}</div>}
    </div>
  )
}
