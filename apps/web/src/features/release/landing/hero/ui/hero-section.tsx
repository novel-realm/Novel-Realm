import { Capture } from '../../captures/ui/capture'
import { DownloadButton } from '../../download/ui/download-button'
import { ReleaseVersion } from '../../download/ui/release-version'
import { useLanguage } from '../../language/hooks/use-language'
import { HERO_COPY } from '../constants/hero.constants'
import { Rift } from './rift'
import { TurnedPhone } from './turned-phone'

export function HeroSection() {
  const { title, pitch } = HERO_COPY[useLanguage().language]

  return (
    <section className='relative grid items-center gap-11 overflow-hidden px-gutter pt-26 pb-14 [--phone-width:min(58vw,300px)] md:min-h-[min(100svh,1080px,110vw)] md:grid-cols-[1.12fr_1fr] md:gap-[clamp(24px,4vw,72px)] md:pt-21 md:pb-11 md:[--phone-width:min(32vw,37svh,430px)]'>
      <Rift direction='down' className='inset-y-0 hidden h-full md:block' />
      <Rift direction='across' className='bottom-0 h-[calc(var(--phone-width)*2.7)] md:hidden' />
      <div className='relative'>
        <h1 className='max-w-[5em] text-[clamp(50px,15.5vw,92px)] leading-[0.93] text-display md:text-[clamp(52px,min(7.8vw,14svh),132px)]'>
          {title}
        </h1>
        <p className='mt-[clamp(20px,2.4vw,34px)] max-w-[25em] text-[clamp(19px,1.55vw,24px)] leading-[1.36] text-balance text-muted-foreground md:max-w-[min(25em,35vw)]'>
          {pitch}
        </p>
        <div className='mt-[clamp(26px,2.8vw,42px)] flex flex-wrap items-center gap-x-5 gap-y-3.5'>
          <DownloadButton />
          <ReleaseVersion />
        </div>
      </div>
      <div className='relative grid place-items-center'>
        <TurnedPhone>
          <Capture name='library' loading='eager' />
        </TurnedPhone>
      </div>
    </section>
  )
}
