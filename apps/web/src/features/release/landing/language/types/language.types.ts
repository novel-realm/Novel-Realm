export type Language = 'fr' | 'en'

/** One text of the page, or a group of them, in each of its languages. */
export type Translated<T> = Record<Language, T>
