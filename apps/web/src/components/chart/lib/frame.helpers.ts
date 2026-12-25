import type { PlotFrame } from '../types/chart.types'

const TOP = 8
const BOTTOM = 26
const DIGIT_WIDTH = 7.4
const LABEL_GAP = 12

interface FrameSize {
  width: number
  height: number
  tickLabels: readonly string[]
  highest: number
}

/** The room the chart draws in, once the widest name of the axis has its place at the left. */
export function plotFrame({ width, height, tickLabels, highest }: FrameSize): PlotFrame {
  const left = Math.max(...tickLabels.map((label) => label.length)) * DIGIT_WIDTH + LABEL_GAP

  return { width, height, left, top: TOP, plotWidth: width - left, plotHeight: height - TOP - BOTTOM, highest }
}

export function yOf(frame: PlotFrame, value: number): number {
  return frame.top + frame.plotHeight - (value / frame.highest) * frame.plotHeight
}

/** The middle of the slot of a day. */
export function dayX(frame: PlotFrame, index: number, count: number): number {
  return frame.left + ((index + 0.5) * frame.plotWidth) / count
}

/** The path of a line through points, in the order they come. */
export function linePath(points: readonly (readonly [horizontal: number, vertical: number])[]): string {
  return points.map(([horizontal, vertical], index) => `${index === 0 ? 'M' : 'L'}${String(horizontal)} ${String(vertical)}`).join('')
}

/** A bar standing on the axis, its two upper corners rounded. */
export function barPath(centre: number, width: number, top: number, bottom: number): string {
  const radius = Math.min(2, bottom - top, width / 2)
  const [left, right] = [centre - width / 2, centre + width / 2].map(String)
  const corner = String(top + radius)

  return `M${left ?? ''} ${String(bottom)}V${corner}q0 ${String(-radius)} ${String(radius)} ${String(-radius)}H${String(centre + width / 2 - radius)}q${String(radius)} 0 ${String(radius)} ${String(radius)}L${right ?? ''} ${String(bottom)}z`
}
