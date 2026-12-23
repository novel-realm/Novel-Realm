import type { Language } from '../types/language.types'

/** French for a browser set to French, English for any other. */
export function preferredLanguage(browserLanguage: string): Language {
  return browserLanguage.toLowerCase().startsWith('fr') ? 'fr' : 'en'
}

export function otherLanguage(language: Language): Language {
  return language === 'fr' ? 'en' : 'fr'
}
