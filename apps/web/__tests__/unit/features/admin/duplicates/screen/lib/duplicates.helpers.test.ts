import { describe, expect, it } from 'vitest'
import { duplicateTotals, readersApart } from '@/features/admin/duplicates/screen/lib/duplicates.helpers'
import { sheetAnswer } from '../../../../../../support/reading-answers'

const discussed = {
  title: 'Shadow Slave',
  sameAuthor: true,
  works: [
    sheetAnswer(1, 'chikari', { readers: 48, comments: 130, reviews: 8 }),
    sheetAnswer(2, 'novelbin', { readers: 12, reviews: 1 }),
    sheetAnswer(3, 'novelfrance', { readers: 5, comments: 4 }),
  ],
}

const silent = {
  title: 'Kill the Sun',
  sameAuthor: true,
  works: [sheetAnswer(4, 'chikari', { readers: 9 }), sheetAnswer(5, 'novelbin', { readers: 7 })],
}

describe('readersApart', () => {
  it('counts the readers of every sheet but the one that keeps the others', () => {
    expect(readersApart(discussed)).toBe(17)
  })

  it('counts nobody while there is no discussion to miss', () => {
    expect(readersApart(silent)).toBe(0)
  })
})

describe('duplicateTotals', () => {
  it('adds up what the novels hold', () => {
    expect(duplicateTotals([discussed, silent])).toEqual({ novels: 2, extraSheets: 3, readersApart: 17, written: 143 })
  })

  it('is all zero without a novel', () => {
    expect(duplicateTotals([])).toEqual({ novels: 0, extraSheets: 0, readersApart: 0, written: 0 })
  })
})
