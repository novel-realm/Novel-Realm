import type { ReactNode } from 'react'
import { LandingHeader } from '../../header/ui/landing-header'
import { LanguageProvider } from '../../language/state/language.provider'

/** What every public page stands in: the bar, and the language it switches for the visit. */
export function PublicFrame({ children }: Readonly<{ children: ReactNode }>) {
  return (
    <LanguageProvider>
      <LandingHeader />
      {children}
    </LanguageProvider>
  )
}
