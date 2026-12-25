import type { Language } from '@/lib/i18n/language.helpers'

/** One text of the page, or a group of them, in each of its languages. */
export type Translated<T> = Record<Language, T>
