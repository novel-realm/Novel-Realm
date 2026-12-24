import { createPortal } from 'react-dom'
import type { TooltipLine } from '../types/chart.types'

const OFFSET = 16
/** What stays free between the tooltip and the edge of a narrow window. */
const EDGE = 8
/** Past this share of the window, the tooltip opens on the left of the pointer. */
const TURNING_SHARE = 0.6

interface ChartTooltipProps {
  left: number
  top: number
  lines: readonly TooltipLine[]
}

/** The values of the point under the pointer. The first line is the one that matters. */
export function ChartTooltip({ left, top, lines }: Readonly<ChartTooltipProps>) {
  const opensLeft = left > window.innerWidth * TURNING_SHARE
  const start = opensLeft ? left - OFFSET : left + OFFSET
  const translate = opensLeft ? `max(-100%, ${String(EDGE - start)}px)` : `min(0px, calc(100vw - 100% - ${String(start + EDGE)}px))`

  return createPortal(
    <div
      role='status'
      className='pointer-events-none fixed z-30 rounded-lg border bg-background px-[11px] py-2 whitespace-nowrap shadow-float'
      style={{ top, left: start, translate }}
    >
      {lines.map((line, index) => (
        <div
          key={line.label}
          className={index === 0 ? 'flex justify-between gap-3.5' : 'flex justify-between gap-3.5 text-muted-foreground'}
        >
          <span>{line.label}</span>
          <span className='font-semibold'>{line.value}</span>
        </div>
      ))}
    </div>,
    document.body,
  )
}
