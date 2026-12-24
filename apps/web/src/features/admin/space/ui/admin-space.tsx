import { useLayoutEffect, useState, type ReactNode } from 'react'
import { ToastProvider } from '@/components/toast/state/toast.provider'
import { useMediaQuery } from '@/hooks/use-media-query'
import { LanguageProvider } from '../state/language.provider'
import { ThemeContext } from '../state/theme.context'
import { readTheme, writeTheme, type Theme } from '../state/theme.storage'

/** Gives the whole document the colours and the letters of the admin space, for as long as one of its pages shows. */
export function AdminSpace({ children }: Readonly<{ children: ReactNode }>) {
  const isDeviceDark = useMediaQuery('(prefers-color-scheme: dark)')
  const [chosen, setChosen] = useState(readTheme)
  const theme: Theme = chosen ?? (isDeviceDark ? 'dark' : 'light')

  useLayoutEffect(() => {
    const { dataset } = document.documentElement

    dataset.space = 'admin'

    dataset.theme = theme

    return () => {
      delete dataset.space
      delete dataset.theme
    }
  }, [theme])

  const switchTheme = () => {
    const next = theme === 'dark' ? 'light' : 'dark'

    writeTheme(next)
    setChosen(next)
  }

  return (
    <ThemeContext value={{ theme, switchTheme }}>
      <title>Administration · Novel Realm</title>
      <meta name='robots' content='noindex' />
      <LanguageProvider>
        <ToastProvider>{children}</ToastProvider>
      </LanguageProvider>
    </ThemeContext>
  )
}
