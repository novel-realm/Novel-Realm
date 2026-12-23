import { Capture } from '../../captures/ui/capture'
import { useLanguage } from '../../language/hooks/use-language'
import { PASSAGE_COPY } from '../constants/passage.constants'
import { PassageThread } from './passage-thread'

const PASSAGE_SIZE = { width: 1040, height: 560 }

export function PassageSection() {
  const { title, text } = PASSAGE_COPY[useLanguage().language]

  return (
    <section className='gap-x-(--section-gap) overflow-hidden bg-muted px-gutter pt-16 [--phone-width:min(72vw,340px)] [--section-gap:clamp(36px,6.2vw,104px)] md:grid md:grid-cols-[1fr_auto] md:pt-[clamp(76px,9vw,150px)] md:[--phone-width:clamp(250px,29vw,410px)]'>
      <div className='min-w-0 md:pb-[clamp(64px,6.4vw,112px)]'>
        <div className='relative -mr-5 md:mr-0'>
          <Capture name='passage' size={PASSAGE_SIZE} />
          <PassageThread />
        </div>
        <h2 className='mt-[clamp(40px,5vw,78px)] mb-6.5 text-[clamp(38px,5.6vw,86px)] text-display'>{title}</h2>
        <p className='max-w-[31em] text-xl text-muted-foreground'>{text}</p>
      </div>
      <div className='phone mx-auto mt-12 h-[calc(var(--phone-width)*1.85)] rounded-b-none border-b-0 md:mt-0 md:h-auto md:min-h-[calc(var(--phone-width)*1.85)]'>
        <div className='absolute inset-x-0 top-0'>
          <Capture name='comments' />
        </div>
      </div>
    </section>
  )
}
