import type { Fact } from './fact-strip'

/** The same facts one under the other, in a narrow column. */
export function FactRows({ facts }: Readonly<{ facts: readonly Fact[] }>) {
  return (
    <dl>
      {facts.map((fact) => (
        <div key={fact.label} className='flex justify-between gap-3.5 border-b py-[7px]'>
          <dt className='text-muted-foreground'>{fact.label}</dt>
          <dd className='text-end'>{fact.value}</dd>
        </div>
      ))}
    </dl>
  )
}
