import { i18n } from '@lingui/core'
import { I18nProvider } from '@lingui/react'
import { Fragment, useState, type ReactNode } from 'react'
import { activateLanguage } from '@/lib/i18n/i18n.service'
import { otherLanguage } from '@/lib/i18n/language.helpers'
import { readLanguage, writeLanguage } from '@/lib/i18n/language.storage'
import { LanguageContext } from './language.context'

function startLanguage() {
  const language = readLanguage()

  activateLanguage(language)

  return language
}

/** Gives the admin space its language, and renders the whole of it again when the language changes. */
export function LanguageProvider({ children }: Readonly<{ children: ReactNode }>) {
  const [language, setLanguage] = useState(startLanguage)

  const switchLanguage = () => {
    const next = otherLanguage(language)

    writeLanguage(next)
    activateLanguage(next)
    setLanguage(next)
  }

  return (
    <LanguageContext value={{ language, switchLanguage }}>
      <I18nProvider i18n={i18n}>
        <Fragment key={language}>{children}</Fragment>
      </I18nProvider>
    </LanguageContext>
  )
}
