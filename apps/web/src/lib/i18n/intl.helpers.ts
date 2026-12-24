import { i18n } from '@lingui/core'

/** English as it is written in Europe: the day before the month, and hours up to 24. */
const localeInUse = () => (i18n.locale === 'fr' ? 'fr-FR' : 'en-GB')

/** Builds a formatter once for each language, and gives the one of the language in use. */
export function perLanguage<T>(create: (locale: string) => T): () => T {
  const made = new Map<string, T>()

  return () => {
    const locale = localeInUse()
    const formatter = made.get(locale) ?? create(locale)

    made.set(locale, formatter)

    return formatter
  }
}
