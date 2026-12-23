import type { RiftBend } from '../types/rift.types'

/** The path of the rift across the hero, narrow where it starts and wide where it ends, both past the edges. */
export const RIFT_BENDS: RiftBend[] = [
  { along: -10, middle: 604, halfWidth: 11 },
  { along: 74, middle: 611, halfWidth: 14 },
  { along: 118, middle: 592, halfWidth: 17 },
  { along: 214, middle: 600, halfWidth: 16 },
  { along: 276, middle: 566, halfWidth: 25 },
  { along: 352, middle: 573, halfWidth: 23 },
  { along: 386, middle: 556, halfWidth: 28 },
  { along: 478, middle: 563, halfWidth: 31 },
  { along: 552, middle: 523, halfWidth: 42 },
  { along: 598, middle: 532, halfWidth: 40 },
  { along: 676, middle: 526, halfWidth: 47 },
  { along: 744, middle: 487, halfWidth: 62 },
  { along: 832, middle: 494, halfWidth: 63 },
  { along: 880, middle: 474, halfWidth: 75 },
  { along: 1010, middle: 451, halfWidth: 98 },
]
