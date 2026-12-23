import { HugeiconsIcon, type IconSvgElement } from '@hugeicons/react'
import { cn } from '@/lib/styling/class-names'

const DEFAULT_SIZE = 20
const DEFAULT_STROKE_WIDTH = 1.8

interface IconProps {
  icon: IconSvgElement
  size?: number
  strokeWidth?: number
  className?: string | undefined
}

/** A Hugeicons icon drawn in `currentColor`, so that `text-primary` colours it. The text beside it says what it means. */
export function Icon({ icon, size = DEFAULT_SIZE, strokeWidth = DEFAULT_STROKE_WIDTH, className }: Readonly<IconProps>) {
  return <HugeiconsIcon aria-hidden='true' icon={icon} size={size} strokeWidth={strokeWidth} className={cn('shrink-0', className)} />
}
