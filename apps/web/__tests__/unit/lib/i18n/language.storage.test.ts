import { afterEach, describe, expect, it, vi } from 'vitest'
import { readLanguage, writeLanguage } from '@/lib/i18n/language.storage'

afterEach(() => {
  vi.restoreAllMocks()
  localStorage.clear()
})

describe('readLanguage', () => {
  it('keeps the choice made on this browser', () => {
    writeLanguage('en')

    expect(readLanguage()).toBe('en')
  })

  it('follows the browser before any choice: French or English', () => {
    localStorage.clear()
    vi.spyOn(navigator, 'language', 'get').mockReturnValueOnce('fr-CA').mockReturnValueOnce('de-DE')

    expect(readLanguage()).toBe('fr')
    expect(readLanguage()).toBe('en')
  })
})
