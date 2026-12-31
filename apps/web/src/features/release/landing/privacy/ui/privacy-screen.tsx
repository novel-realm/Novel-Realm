import { LandingFooter } from '../../closing/ui/landing-footer'
import { useLanguage } from '../../language/hooks/use-language'
import { PRIVACY_COPY, PRIVACY_UPDATED_ON } from '../constants/privacy.constants'
import { PrivacySection } from './privacy-section'

/** The privacy policy: what the project keeps about a member, why, and how to erase it. */
export function PrivacyScreen() {
  const { language } = useLanguage()
  const { title, updated, introduction, subjects } = PRIVACY_COPY[language]
  const date = new Intl.DateTimeFormat(language, { dateStyle: 'long', timeZone: 'UTC' }).format(new Date(PRIVACY_UPDATED_ON))

  return (
    <main className='px-gutter pt-22.5 lg:pt-35'>
      <title>{`${title} · Novel Realm`}</title>
      <div className='mx-auto max-w-250'>
        <h1 className='text-[clamp(32px,10.2vw,76px)] text-display'>{title}</h1>
        <p className='mt-3.5 text-[15px]/5.5 font-semibold text-muted-foreground lg:mt-5'>
          {updated} <time dateTime={PRIVACY_UPDATED_ON}>{date}</time>
        </p>
        <p className='mt-5 mb-8 max-w-190 text-lg/7 font-medium lg:mt-7 lg:mb-14 lg:text-[21px]/8'>{introduction}</p>
        {subjects.map((subject) => (
          <PrivacySection key={subject.title} subject={subject} />
        ))}
        <LandingFooter />
      </div>
    </main>
  )
}
