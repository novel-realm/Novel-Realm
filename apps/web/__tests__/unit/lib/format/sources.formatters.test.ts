import { describe, expect, it } from 'vitest'
import { formatLanguages } from '@/lib/format/sources.formatters'

describe('formatLanguages', () => {
  it('joins the names under one capital', () => {
    expect(formatLanguages(['en', 'fr'])).toBe('Anglais, français')
  })

  it('names a source that holds every language', () => {
    expect(formatLanguages(['all'])).toBe('Toutes')
  })

  it('is empty without a language', () => {
    expect(formatLanguages([])).toBe('')
  })
})
