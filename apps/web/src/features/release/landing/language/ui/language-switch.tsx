import { useLanguage } from '../hooks/use-language'
import { otherLanguage } from '@/lib/i18n/language.helpers'
import type { Translated } from '../types/language.types'

const LANGUAGE_NAMES: Translated<string> = { fr: 'Français', en: 'English' }

/** Reads in the language it leads to, for whoever does not understand the current one. */
export function LanguageSwitch({ className }: Readonly<{ className?: string }>) {
  const { language, switchLanguage } = useLanguage()
  const target = otherLanguage(language)

  return (
    <button type='button' lang={target} aria-label={LANGUAGE_NAMES[target]} onClick={switchLanguage} className={className}>
      {target.toUpperCase()}
    </button>
  )
}
