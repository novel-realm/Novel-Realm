import { createContext } from 'react'
import type { Language } from '@/lib/i18n/language.helpers'

interface LanguageChoice {
  language: Language
  switchLanguage: () => void
}

export const LanguageContext = createContext<LanguageChoice | null>(null)
