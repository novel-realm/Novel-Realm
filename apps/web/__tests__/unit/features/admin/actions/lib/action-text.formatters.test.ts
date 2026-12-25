import { describe, expect, it } from 'vitest'
import { formatAction } from '@/features/admin/actions'
import type { ModerationActionResponse } from '@/lib/api/schema'
import { HIDDEN_MESSAGE } from '../../../../../support/moderation-cases'

const ACTIONS: [string, Partial<ModerationActionResponse>][] = [
  ['Message masqué', {}],
  ['Message masqué, suspendu 7 jours', { suspension: 'SEVEN_DAYS' }],
  ['Averti, suspendu définitivement', { kind: 'WARNED', suspension: 'FINAL' }],
  ['Suspendu 30 jours', { kind: 'SUSPENDED', suspension: 'THIRTY_DAYS' }],
  ['Caché jusqu’au chapitre 540', { kind: 'HID_UNTIL_CHAPTER', detail: '540' }],
  ['Renommé (Moonpen)', { kind: 'RENAMED', detail: 'Moonpen' }],
]

describe('formatAction', () => {
  it.each(ACTIONS)('says « %s »', (words, action) => {
    expect(formatAction({ ...HIDDEN_MESSAGE, ...action })).toBe(words)
  })
})
