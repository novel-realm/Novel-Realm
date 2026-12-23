import type { Point, RiftBend, RiftFace } from '../types/rift.types'

// The far edge stands a little closer and lower than the near one, which gives the ground its thickness.
const FAR_EDGE_REACH = 0.94
const FAR_EDGE_DROP = 7
// How deep the wall goes at each bend, in half widths. The two depths alternate, so that its foot is as broken as its top.
const WALL_DEPTHS = [0.7, 0.95] as const
const WALL_SLOPE = 0.5

function nearEdge({ along, middle, halfWidth }: RiftBend): Point {
  return { x: middle - halfWidth, y: along }
}

function farEdge({ along, middle, halfWidth }: RiftBend): Point {
  return { x: middle + halfWidth * FAR_EDGE_REACH, y: along + FAR_EDGE_DROP }
}

function wallFoot(bend: RiftBend, index: number): Point {
  const top = farEdge(bend)
  const depth = bend.halfWidth * (index % 2 === 0 ? WALL_DEPTHS[0] : WALL_DEPTHS[1])

  return { x: top.x - depth, y: top.y + depth * WALL_SLOPE }
}

/** The outline of the gap between the two sides of the rift. */
export function riftGap(bends: readonly RiftBend[]): Point[] {
  return [...bends.map(nearEdge), ...bends.map(farEdge).toReversed()]
}

/** The far wall, folded at each bend: two faces from one bend to the next, one turned to the light and one away. */
export function riftWall(bends: readonly RiftBend[]): RiftFace[] {
  return bends.slice(1).flatMap((next, index) => {
    const bend = bends[index]

    if (bend === undefined) return []

    const top = farEdge(bend)
    const nextFoot = wallFoot(next, index + 1)
    const [upper, lower] = index % 2 === 0 ? (['plain', 'shaded'] as const) : (['lit', 'plain'] as const)

    return [
      { tone: upper, corners: [top, farEdge(next), nextFoot] },
      { tone: lower, corners: [top, nextFoot, wallFoot(bend, index)] },
    ]
  })
}
