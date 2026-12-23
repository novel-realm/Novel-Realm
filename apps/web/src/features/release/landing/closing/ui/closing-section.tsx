import qrCode from '@/assets/landing/download-qr.svg'
import { DownloadButton } from '../../download/ui/download-button'
import { useLanguage } from '../../language/hooks/use-language'
import { CLOSING_COPY } from '../constants/closing.constants'
import { LandingFooter } from './landing-footer'

const QR_CODE_SIZE = 94

export function ClosingSection() {
  const copy = CLOSING_COPY[useLanguage().language]

  return (
    <section className='bg-muted px-gutter pt-[clamp(76px,8.5vw,140px)]'>
      <div className='gap-8 lg:flex lg:items-end lg:justify-between'>
        <h2 className='text-[clamp(52px,9.6vw,156px)] whitespace-nowrap text-primary text-display'>{copy.title}</h2>
        <div className='mt-7 flex items-center gap-5.5 lg:mt-0 lg:pb-3'>
          <DownloadButton />
          <img
            src={qrCode}
            alt={copy.qrCode}
            width={QR_CODE_SIZE}
            height={QR_CODE_SIZE}
            className='hidden size-28 rounded-2xl bg-(--qr-paper) p-2.25 xl:block'
          />
        </div>
      </div>
      <dl className='mt-[clamp(48px,6vw,90px)] grid gap-x-[clamp(24px,4vw,64px)] gap-y-6 md:grid-cols-3 md:gap-y-10'>
        {copy.facts.map(({ subject, text }) => (
          <div key={subject}>
            <dt className='mb-1.5 text-[22px] font-extrabold tracking-tight'>{subject}</dt>
            <dd className='max-w-[27em] text-muted-foreground'>{text}</dd>
          </div>
        ))}
      </dl>
      <LandingFooter credits={copy.credits} />
    </section>
  )
}
