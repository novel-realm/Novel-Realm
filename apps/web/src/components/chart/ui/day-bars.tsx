import { barPath, dayX, yOf } from '../lib/frame.helpers'
import type { PlotFrame } from '../types/chart.types'

const WIDEST = 34
const NARROWEST = 2
const SLOT_SHARE = 0.68
/** A day with little still shows. */
const LOWEST = 1.5

interface DayBarsProps {
  frame: PlotFrame
  values: readonly number[]
}

/** One bar per day. The last one is lighter: its day is still running. */
export function DayBars({ frame, values }: Readonly<DayBarsProps>) {
  const width = Math.max(NARROWEST, Math.min(WIDEST, (frame.plotWidth / values.length) * SLOT_SHARE))
  const bottom = frame.top + frame.plotHeight

  return values.map((value, index) => {
    if (value === 0) return null

    const centre = dayX(frame, index, values.length)
    const top = Math.min(yOf(frame, value), bottom - LOWEST)

    return (
      <path key={centre} d={barPath(centre, width, top, bottom)} className='fill-series' opacity={index === values.length - 1 ? 0.5 : 1} />
    )
  })
}
