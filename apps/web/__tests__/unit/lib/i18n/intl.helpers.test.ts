import { describe, expect, it, vi } from 'vitest'
import { formatDate } from '@/lib/dates/dates.formatters'
import { formatCount, formatShare } from '@/lib/format/numbers.formatters'
import { formatLanguages } from '@/lib/format/sources.formatters'
import { activateLanguage } from '@/lib/i18n/i18n.service'
import { perLanguage } from '@/lib/i18n/intl.helpers'

describe('perLanguage', () => {
  it('writes dates, numbers and names as the language in use does', () => {
    expect([formatCount(1234), formatShare(0.42), formatLanguages(['en', 'fr'])]).toEqual(['1\u202f234', '42\u00a0%', 'Anglais, français'])

    activateLanguage('en')

    expect([formatCount(1234), formatShare(0.42), formatLanguages(['en', 'fr'])]).toEqual(['1,234', '42%', 'English, French'])
    expect(formatDate('2026-12-24T12:00:00Z')).toBe('24 December 2026')
  })

  it('builds each formatter once', () => {
    const create = vi.fn((locale: string) => ({ locale }))
    const formatter = perLanguage(create)

    formatter()

    expect(formatter()).toEqual({ locale: 'fr-FR' })
    expect(create).toHaveBeenCalledOnce()
  })
})
