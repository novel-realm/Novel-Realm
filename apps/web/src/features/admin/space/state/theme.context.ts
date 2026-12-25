import { createContext } from 'react'
import type { Theme } from './theme.storage'

export const ThemeContext = createContext<{ theme: Theme; switchTheme: () => void } | null>(null)
