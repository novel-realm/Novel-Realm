import { Link } from 'react-router'
import { LogoIcon } from '@/components/logo/ui/logo'
import { Button } from '@/components/primitives/button'
import { paths } from '@/lib/routing/paths.constants'
import { cn } from '@/lib/styling/class-names'
import { DownloadLink } from '../../download/ui/download-link'
import { useLanguage } from '../../language/hooks/use-language'
import type { Translated } from '../../language/types/language.types'
import { LanguageSwitch } from '../../language/ui/language-switch'
import { COMMUNITY_LINKS } from '../../links/constants/community.constants'
import { useIsPageScrolled } from '../hooks/use-is-page-scrolled'

const DOWNLOAD: Translated<string> = { fr: 'Télécharger', en: 'Download' }
const TOP_OF_HOME = { pathname: paths.home, hash: '#top' }
const ROUND_CONTROL = 'grid h-11 min-w-11 cursor-pointer place-items-center rounded-full hover:bg-foreground/10'

/** The bar of the public pages, which lets the rift of the hero run behind it until the page scrolls. */
export function LandingHeader() {
  const { language } = useLanguage()
  const isScrolled = useIsPageScrolled()

  return (
    <header
      className={cn(
        'fixed inset-x-0 top-0 z-10 flex h-15.5 items-center gap-0.5 pr-2.5 pl-4 text-base font-semibold transition-colors md:h-17 md:px-gutter',
        isScrolled && 'bg-background',
      )}
    >
      <Link
        to={TOP_OF_HOME}
        aria-label='Novel Realm'
        className='mr-auto flex h-11 items-center gap-2 text-[21px] font-extrabold tracking-tight'
      >
        <LogoIcon className='-ml-1 size-7' />
        <span className='hidden md:inline'>Novel Realm</span>
      </Link>
      {COMMUNITY_LINKS.map((link) => (
        <a key={link.name} href={link.href} aria-label={link.name} title={link.name} className={ROUND_CONTROL}>
          <svg viewBox='0 0 24 24' aria-hidden='true' className='size-5.25 fill-current'>
            <path d={link.mark} />
          </svg>
        </a>
      ))}
      <LanguageSwitch className={ROUND_CONTROL} />
      <Button asChild className='ml-1 h-11 rounded-full px-4 text-base md:ml-2 md:px-5'>
        <DownloadLink>{DOWNLOAD[language]}</DownloadLink>
      </Button>
    </header>
  )
}
