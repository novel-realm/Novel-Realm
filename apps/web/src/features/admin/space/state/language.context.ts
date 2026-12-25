import { createContext } from 'react'
import type { Language } from '@/lib/i18n/language.helpers'

export const LanguageContext = createContext<{ language: Language; switchLanguage: () => void } | null>(null)
