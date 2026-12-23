import { createContext } from 'react'
import type { Language } from '../types/language.types'

interface LanguageChoice {
  language: Language
  switchLanguage: () => void
}

export const LanguageContext = createContext<LanguageChoice | null>(null)
