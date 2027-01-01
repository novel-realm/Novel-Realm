import { t } from '@lingui/core/macro'
import { perLanguage } from '../i18n/intl.helpers'

/** The names the sources go by, for the keys that do not read as one. */
const SOURCE_NAMES: Readonly<Record<string, string>> = {
  archiveofourown: 'Archive of Our Own',
  novelbin: 'NovelBin',
  novelfrance: 'NovelFrance',
  royalroad: 'Royal Road',
}

const languages = perLanguage((locale) => new Intl.DisplayNames(locale, { type: 'language' }))

const nameLanguage = (tag: string) => (tag === 'all' ? t`All languages` : (languages().of(tag) ?? tag))

const capitalised = (word: string) => word.charAt(0).toUpperCase() + word.slice(1)

/** « Royal Road », for the key `royalroad` of a source; the fixed name of a source of a repository stays as it is. */
export function formatSource(key: string): string {
  return SOURCE_NAMES[key] ?? (key.includes(':') ? key : capitalised(key))
}

/** « French », for the tag `fr`, and « Unknown » for an account that never said its language. */
export function formatLanguage(tag: string | null): string {
  return tag === null ? t`Unknown` : capitalised(nameLanguage(tag))
}

/** « English, French », for the languages of a source; empty when it names none. */
export function formatLanguages(tags: readonly string[]): string {
  return capitalised(tags.map(nameLanguage).join(', '))
}
