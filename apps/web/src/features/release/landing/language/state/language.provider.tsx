import { useEffect, useState, type ReactNode } from 'react'
import { otherLanguage, preferredLanguage } from '@/lib/i18n/language.helpers'
import { LanguageContext } from './language.context'

export function LanguageProvider({ children }: Readonly<{ children: ReactNode }>) {
  const [language, setLanguage] = useState(() => preferredLanguage(navigator.language))

  useEffect(() => {
    document.documentElement.lang = language
  }, [language])

  const switchLanguage = () => {
    setLanguage(otherLanguage)
  }

  return <LanguageContext value={{ language, switchLanguage }}>{children}</LanguageContext>
}
