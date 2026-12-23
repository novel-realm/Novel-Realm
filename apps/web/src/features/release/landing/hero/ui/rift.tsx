import { cn } from '@/lib/styling/class-names'
import { RIFT_BENDS } from '../constants/rift.constants'
import { riftGap, riftWall } from '../lib/rift.helpers'
import type { Point, RiftFace } from '../types/rift.types'

const GRID = 1000
const GAP = riftGap(RIFT_BENDS)
const WALL = riftWall(RIFT_BENDS)
const TONE_CLASSES: Record<RiftFace['tone'], string> = { lit: 'fill-rift-lit', plain: 'fill-rift-plain', shaded: 'fill-rift-shaded' }

interface RiftProps {
  /** Down the hero, between its two columns, or across it, behind the phone. */
  direction: 'down' | 'across'
  className?: string
}

/** The rift that parts the ground of the hero, stretched to the box it is given. */
export function Rift({ direction, className }: Readonly<RiftProps>) {
  const place = ({ x, y }: Point) => (direction === 'down' ? `${String(x)},${String(y)}` : `${String(y)},${String(GRID - x)}`)
  const outline = (corners: Point[]) => corners.map(place).join(' ')

  return (
    <svg
      viewBox={`0 0 ${String(GRID)} ${String(GRID)}`}
      preserveAspectRatio='none'
      aria-hidden='true'
      className={cn('absolute inset-x-0 w-full', className)}
    >
      <polygon points={outline(GAP)} className='fill-rift' />
      {WALL.map(({ tone, corners }) => (
        <polygon key={outline(corners)} points={outline(corners)} className={TONE_CLASSES[tone]} />
      ))}
    </svg>
  )
}
