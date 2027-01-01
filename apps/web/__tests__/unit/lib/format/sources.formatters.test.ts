import { describe, expect, it } from 'vitest'
import { formatLanguages, formatSource } from '@/lib/format/sources.formatters'

describe('formatSource', () => {
  it('names a source of the index, and leaves the fixed name of one of a repository as it is', () => {
    expect(formatSource('royalroad')).toBe('Royal Road')
    expect(formatSource('chikari')).toBe('Chikari')
    expect(formatSource('lnreader:royalroad')).toBe('lnreader:royalroad')
  })
})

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
