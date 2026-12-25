import type { ReactNode } from 'react'

export interface Fact {
  label: string
  value: ReactNode
}

/** What is known of one thing, side by side over the width of the page. */
export function FactStrip({ facts }: Readonly<{ facts: readonly Fact[] }>) {
  return (
    <dl className='flex flex-wrap justify-between gap-x-5 gap-y-3 border-b pt-3 pb-[13px] max-[900px]:grid max-[900px]:grid-cols-3 max-[680px]:grid-cols-2'>
      {facts.map((fact) => (
        <div key={fact.label} className='min-w-0'>
          <dt className='text-[13px] text-muted-foreground'>{fact.label}</dt>
          <dd className='mt-px truncate font-medium'>{fact.value}</dd>
        </div>
      ))}
    </dl>
  )
}
