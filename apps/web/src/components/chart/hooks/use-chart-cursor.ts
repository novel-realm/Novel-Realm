import { useState, type KeyboardEvent, type PointerEvent } from 'react'

interface Cursor {
  index: number
  /** Where the tooltip stands, in the window. */
  left: number
  top: number
}

const TOOLTIP_TOP = 14

/**
 * The point of a chart under the pointer, or the one the arrows reached. `xOf` gives the place of a point in the chart.
 */
export function useChartCursor(count: number, xOf: (index: number) => number) {
  const [cursor, setCursor] = useState<Cursor | null>(null)

  const nearest = (offset: number) => {
    const distances = Array.from({ length: count }, (_, index) => Math.abs(xOf(index) - offset))

    return distances.indexOf(Math.min(...distances))
  }

  const follow = (event: PointerEvent<SVGSVGElement>) => {
    const box = event.currentTarget.getBoundingClientRect()

    setCursor({ index: nearest(event.clientX - box.left), left: event.clientX, top: box.top + TOOLTIP_TOP })
  }

  const step = (event: KeyboardEvent<SVGSVGElement>) => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return

    event.preventDefault()
    const offset = event.key === 'ArrowLeft' ? -1 : 1
    const from = cursor?.index ?? (offset < 0 ? count : -1)
    const index = Math.max(0, Math.min(count - 1, from + offset))
    const box = event.currentTarget.getBoundingClientRect()

    setCursor({ index, left: box.left + xOf(index), top: box.top + TOOLTIP_TOP })
  }

  const leave = () => {
    setCursor(null)
  }

  return { cursor, handlers: { onPointerMove: follow, onPointerLeave: leave, onBlur: leave, onKeyDown: step } }
}
