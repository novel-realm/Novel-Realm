import { wordsOf } from '../lib/passage.helpers'
import type { Passage, PassagePart } from '../types/privacy.types'

function PassageWords({ part }: Readonly<{ part: PassagePart }>) {
  if (typeof part === 'string') return part

  const words = part.href === undefined ? wordsOf(part) : <PassageLink href={part.href}>{wordsOf(part)}</PassageLink>

  return 'strong' in part ? <strong className='font-bold text-foreground'>{words}</strong> : words
}

function PassageLink({ href, children }: Readonly<{ href: string; children: string }>) {
  return (
    <a href={href} className='text-primary underline underline-offset-4'>
      {children}
    </a>
  )
}

export function PrivacyPassage({ passage }: Readonly<{ passage: Passage }>) {
  return passage.map((part) => <PassageWords key={wordsOf(part)} part={part} />)
}
