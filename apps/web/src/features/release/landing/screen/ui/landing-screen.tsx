import { ClosingSection } from '../../closing/ui/closing-section'
import { FeedSection } from '../../feed/ui/feed-section'
import { LandingHeader } from '../../header/ui/landing-header'
import { HeroSection } from '../../hero/ui/hero-section'
import { LanguageProvider } from '../../language/state/language.provider'
import { PassageSection } from '../../passage/ui/passage-section'

/** The public page of the app: what it is, how reading and talking look in it, and where to download it. */
export function LandingScreen() {
  return (
    <LanguageProvider>
      <LandingHeader />
      <main id='top' className='overflow-x-clip text-lg font-medium'>
        <HeroSection />
        <PassageSection />
        <FeedSection />
        <ClosingSection />
      </main>
    </LanguageProvider>
  )
}
