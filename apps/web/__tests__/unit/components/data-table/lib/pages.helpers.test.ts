import { describe, expect, it } from 'vitest'
import { fittingRows, pageOf } from '@/components/data-table/lib/pages.helpers'

describe('fittingRows', () => {
  it('fills what is left of the screen under what stands above', () => {
    expect(fittingRows({ above: 46, height: 796, isPhone: false })).toBe(17)
    expect(fittingRows({ above: 493, height: 796, isPhone: false })).toBe(5)
    expect(fittingRows({ above: 180, height: 740, isPhone: true })).toBe(10)
  })

  it('fills a screen of its own once the list starts too low', () => {
    expect(fittingRows({ above: 640, height: 796, isPhone: false })).toBe(18)
    expect(fittingRows({ above: 1200, height: 740, isPhone: true })).toBe(14)
  })

  it('stays between a few rows and what the API gives at a time', () => {
    expect(fittingRows({ above: 0, height: 180, isPhone: false })).toBe(5)
    expect(fittingRows({ above: 0, height: 4000, isPhone: false })).toBe(50)
  })
})

describe('pageOf', () => {
  it('gives the rows of the page, or of the last one when fewer are left', () => {
    expect(pageOf(['a', 'b', 'c'], 0, 2)).toEqual({ page: 0, shown: ['a', 'b'] })
    expect(pageOf(['a', 'b', 'c'], 7, 2)).toEqual({ page: 1, shown: ['c'] })
    expect(pageOf([], 2, 20)).toEqual({ page: 0, shown: [] })
  })
})
