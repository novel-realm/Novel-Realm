import { i18n } from '@lingui/core'
import { messages as english } from '@/locales/en/messages.po'
import { messages as french } from '@/locales/fr/messages.po'
import type { Language } from './language.helpers'

i18n.load({ en: english, fr: french })

/** Every text asked for from now on is in this language; what is already on screen has to render again. */
export function activateLanguage(language: Language): void {
  i18n.activate(language)
  // Screen readers read it, and so does the client of the API, which asks for its messages in the same language.
  document.documentElement.lang = language
}
