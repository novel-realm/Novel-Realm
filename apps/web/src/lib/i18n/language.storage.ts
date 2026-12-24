import { preferredLanguage, type Language } from './language.helpers'

const KEY = 'novelrealm.admin.language'

/** The language chosen on this browser for the admin space, or else the one of the browser. */
export function readLanguage(): Language {
  const chosen = localStorage.getItem(KEY)

  return chosen === 'en' || chosen === 'fr' ? chosen : preferredLanguage(navigator.language)
}

export function writeLanguage(language: Language): void {
  localStorage.setItem(KEY, language)
}
