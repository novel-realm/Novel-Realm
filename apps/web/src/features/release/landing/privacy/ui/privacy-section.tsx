import { textOf } from '../lib/passage.helpers'
import type { PrivacySubject } from '../types/privacy.types'
import { PrivacyPassage } from './privacy-passage'

/** A subject of the policy, its title beside its text on a wide screen and above it on a phone. */
export function PrivacySection({ subject }: Readonly<{ subject: PrivacySubject }>) {
  const { title, paragraphs = [], items = [], note } = subject

  return (
    <section className='gap-10 border-t-[1.5px] pt-6 pb-2 lg:grid lg:grid-cols-[300px_minmax(0,1fr)] lg:pt-7 lg:pb-4'>
      <h2 className='mb-2.5 text-[22px]/7 font-extrabold tracking-tight lg:mb-0'>{title}</h2>
      <div className='text-[17px]/6.5 text-muted-foreground lg:text-lg/7 [&_:is(p,li)]:mb-3'>
        {paragraphs.map((passage) => (
          <p key={textOf(passage)}>
            <PrivacyPassage passage={passage} />
          </p>
        ))}
        {items.length > 0 && (
          <ul>
            {items.map((passage) => (
              <li key={textOf(passage)}>
                <PrivacyPassage passage={passage} />
              </li>
            ))}
          </ul>
        )}
        {note !== undefined && (
          <p>
            <PrivacyPassage passage={note} />
          </p>
        )}
      </div>
    </section>
  )
}
