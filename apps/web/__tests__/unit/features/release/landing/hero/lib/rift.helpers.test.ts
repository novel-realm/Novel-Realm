import { describe, expect, it } from 'vitest'
import { riftGap, riftWall } from '@/features/release/landing/hero/lib/rift.helpers'
import type { RiftBend } from '@/features/release/landing/hero/types/rift.types'

const BENDS: RiftBend[] = [
  { along: 0, middle: 600, halfWidth: 10 },
  { along: 400, middle: 560, halfWidth: 30 },
  { along: 1000, middle: 450, halfWidth: 100 },
]

describe('riftGap', () => {
  it('goes down the near edge and back up the far one, wider at each bend', () => {
    const gap = riftGap(BENDS)
    const widths = BENDS.map((_, index) => (gap.at(-1 - index)?.x ?? 0) - (gap[index]?.x ?? 0))

    expect(gap).toHaveLength(6)
    expect(gap[0]).toEqual({ x: 590, y: 0 })
    expect(widths).toEqual(widths.toSorted((narrow, wide) => narrow - wide))
  })
})

describe('riftWall', () => {
  it('hangs two faces of different tones between two bends', () => {
    const tones = riftWall(BENDS).map((face) => face.tone)

    expect(tones).toEqual(['plain', 'shaded', 'lit', 'plain'])
  })

  it('leaves no hole between a stretch of the wall and the next', () => {
    const faces = riftWall(BENDS).map((face) => face.corners)
    const [upper, lower, nextUpper, nextLower] = faces

    expect(faces.map((corners) => corners.length)).toEqual([3, 3, 3, 3])
    expect(nextUpper?.[0]).toEqual(upper?.[1])
    expect(nextLower?.[2]).toEqual(lower?.[1])
  })

  it('has nothing to fold with a single bend', () => {
    expect(riftWall(BENDS.slice(0, 1))).toEqual([])
  })
})
