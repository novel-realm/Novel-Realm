import { describe, expect, it } from 'vitest'
import { mergeReport } from '@/features/admin/duplicates/merge/lib/merge-report.formatters'
import { sheetAnswer } from '../../../../../../support/reading-answers'

const kept = sheetAnswer(1, 'chikari')
const first = sheetAnswer(2, 'novelbin')
const second = sheetAnswer(3, 'royalroad', { sources: ['royalroad', 'wattpad'] })
const orphan = sheetAnswer(4, '', { sources: [] })

describe('mergeReport', () => {
  it('counts the sheets that became one, the kept one with them', () => {
    const report = mergeReport({ title: 'Shadow Slave', kept, absorbed: [first, second] }, { merged: [first, second], refusal: null })

    expect(report).toBe('Shadow Slave\u00a0: 3\u00a0fiches fusionnées')
  })

  it('names what is merged, what is still apart and why it stopped', () => {
    const merge = { title: 'Shadow Slave', kept, absorbed: [first, second, orphan] }

    expect(mergeReport(merge, { merged: [first], refusal: 'Fiche verrouillée.' })).toBe(
      'Shadow Slave\u00a0: fusion arrêtée. Avec Chikari\u00a0: NovelBin. Encore à part\u00a0: Royal Road + Wattpad, Sans source. Fiche verrouillée.',
    )
  })
})
