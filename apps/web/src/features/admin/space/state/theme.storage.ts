import { z } from 'zod'

const KEY = 'novelrealm.admin.theme'
const themeSchema = z.enum(['light', 'dark'])

export type Theme = z.infer<typeof themeSchema>

/** The theme chosen on this browser, or null for the one of the device. */
export function readTheme(): Theme | null {
  return themeSchema.safeParse(localStorage.getItem(KEY)).data ?? null
}

export function writeTheme(theme: Theme): void {
  localStorage.setItem(KEY, theme)
}
