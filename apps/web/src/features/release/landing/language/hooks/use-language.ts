import { use } from 'react'
import { InvariantError } from '@/lib/errors/invariant-error'
import { LanguageContext } from '../state/language.context'

export function useLanguage() {
  const choice = use(LanguageContext)

  if (choice === null) throw new InvariantError('useLanguage is read outside LanguageProvider')

  return choice
}
