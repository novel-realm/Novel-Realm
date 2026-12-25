/** Durations are in milliseconds, and their axis steps on round minutes and hours. */
export type ChartUnit = 'count' | 'duration'

/** The rectangle a chart draws in, inside the room its labels take. */
export interface PlotFrame {
  width: number
  height: number
  left: number
  top: number
  plotWidth: number
  plotHeight: number
  /** The value at the top of the axis. */
  highest: number
}

export interface TooltipLine {
  label: string
  value: string
}
