import { use } from 'react'
import { InvariantError } from '@/lib/errors/invariant-error'
import { ThemeContext } from '../state/theme.context'

export function useTheme() {
  const theme = use(ThemeContext)

  if (theme === null) throw new InvariantError('useTheme is read outside AdminSpace')

  return theme
}
