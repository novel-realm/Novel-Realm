import { describe, expect, it } from 'vitest'
import { addDays, formatAgo, formatDate, formatDay, formatLongDay, formatMoment } from '@/lib/dates/dates.formatters'

describe('the days of the API', () => {
  it('counts days across a month and a year', () => {
    expect(addDays('2026-12-30', 3)).toBe('2027-01-02')
    expect(addDays('2027-01-01', -1)).toBe('2026-12-31')
  })

  it('writes a day short and long', () => {
    expect(formatDay('2026-12-24')).toBe('24 déc.')
    expect(formatLongDay('2026-12-24')).toBe('jeudi 24 décembre')
  })

  it('writes an instant with its year, or with its hour', () => {
    expect(formatDate('2026-12-24T12:00:00Z')).toBe('24 décembre 2026')
    expect(formatMoment('2026-12-24T12:05:00Z')).toMatch(/^24 déc\., \d{2}:05$/)
  })
})

describe('formatAgo', () => {
  const now = new Date(2026, 11, 24, 0, 30)

  it.each([
    [new Date(2026, 11, 24, 0, 10), 'Aujourd’hui'],
    [new Date(2026, 11, 23, 23, 50), 'Hier'],
    [new Date(2026, 11, 18, 12), 'Il y a 6 jours'],
    [new Date(2026, 11, 17, 12), '17 déc.'],
  ])('tells %s as %s', (date, told) => {
    expect(formatAgo(date.toISOString(), now)).toBe(told)
  })
})
