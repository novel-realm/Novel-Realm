import { Capture } from '../../captures/ui/capture'
import { useLanguage } from '../../language/hooks/use-language'
import { FEED_COPY } from '../constants/feed.constants'

/** The Feed on two phones: the first leaves by the bottom of the section, the second comes in by its top. */
export function FeedSection() {
  const { title, story, text } = FEED_COPY[useLanguage().language]

  return (
    <section className='grid items-center gap-11 overflow-hidden px-gutter pt-16 [--phone-shift:calc(var(--phone-width)*0.306)] [--phone-width:min(72vw,340px)] md:grid-cols-[auto_1fr] md:gap-[clamp(40px,6vw,100px)] md:pt-0 md:[--phone-width:clamp(200px,23.6vw,370px)]'>
      <div className='order-2 flex h-[calc(var(--phone-width)*1.67)] justify-center gap-[clamp(18px,2.4vw,38px)] md:order-none md:h-[calc(var(--phone-width)*2.222)]'>
        <div className='phone mt-(--phone-shift) hidden md:block'>
          <Capture name='feed' />
        </div>
        <div className='phone md:-mt-(--phone-shift)'>
          <Capture name='thread' />
        </div>
      </div>
      <div className='min-w-0'>
        <h2 className='text-[clamp(40px,4.9vw,78px)] text-display'>{title}</h2>
        <p className='mt-[clamp(24px,2.6vw,40px)] max-w-[27em] text-[clamp(21px,1.85vw,28px)] leading-[1.3] font-bold tracking-tight'>
          {story}
        </p>
        <p className='mt-5 max-w-[27em] text-xl text-muted-foreground'>{text}</p>
      </div>
    </section>
  )
}
