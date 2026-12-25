import type { ReactNode } from 'react'
import { cn } from '@/lib/styling/class-names'

export interface Figure<Id extends string = string> {
  id: Id
  label: string
  value: string
  /** The line under the value: the period before, or what the figure is a share of. */
  note: ReactNode
}

interface FigureStripProps<Id extends string> {
  figures: readonly Figure<Id>[]
  /** With `onSelect`, the figures are tabs over the chart that follows them. */
  selected?: Id | undefined
  onSelect?: ((id: Id) => void) | undefined
  /** Smaller values, for those written in words. */
  size?: 'number' | 'words' | undefined
}

/** On a wide screen, every figure on one line. */
const WIDE_COLUMNS: Readonly<Record<number, string>> = {
  3: 'grid-cols-3',
  4: 'grid-cols-4',
  5: 'grid-cols-5',
  7: 'grid-cols-7',
  8: 'grid-cols-8',
}

const CELL =
  'relative min-w-0 border-l px-4 pt-3.5 pb-[13px] text-start max-[1180px]:border-t max-[680px]:px-3 max-[680px]:pt-[11px] max-[680px]:pb-[11px]'

const SELECTED =
  'hover:[&>span:first-child]:text-primary aria-pressed:after:absolute aria-pressed:after:inset-x-0 aria-pressed:after:-bottom-px aria-pressed:after:h-0.5 aria-pressed:after:bg-primary aria-pressed:[&>span:first-child]:text-primary'

function FigureLines({ figure, size }: Readonly<{ figure: Figure; size: 'number' | 'words' }>) {
  return (
    <>
      <span className='block truncate text-[13px] text-muted-foreground'>{figure.label}</span>
      <strong
        className={cn(
          'block text-[23px] leading-[1.35] font-semibold tracking-[-0.035em] whitespace-nowrap max-[680px]:text-xl',
          size === 'words' && 'text-[18px] leading-[1.35] tracking-[-0.02em] max-[680px]:text-[18px]',
        )}
      >
        {figure.value}
      </strong>
      <span className='block truncate text-[13px] text-muted-foreground'>{figure.note}</span>
    </>
  )
}

/** The key figures of a page in one line, on a grid of three then two columns once the screen is narrow. */
export function FigureStrip<Id extends string>({ figures, selected, onSelect, size = 'number' }: Readonly<FigureStripProps<Id>>) {
  return (
    // The first border of each line is hidden behind the edge, whatever the number of columns.
    <div className='overflow-hidden'>
      <div
        className={cn(
          '-mt-px -ml-[17px] grid border-b max-[1180px]:grid-cols-3 max-[680px]:-ml-[13px] max-[680px]:grid-cols-2',
          WIDE_COLUMNS[figures.length] ?? 'grid-cols-6',
        )}
      >
        {figures.map((figure) =>
          onSelect === undefined ? (
            <div key={figure.id} className={CELL}>
              <FigureLines figure={figure} size={size} />
            </div>
          ) : (
            <button
              key={figure.id}
              type='button'
              aria-pressed={figure.id === selected}
              onClick={() => {
                onSelect(figure.id)
              }}
              className={cn(CELL, SELECTED)}
            >
              <FigureLines figure={figure} size={size} />
            </button>
          ),
        )}
      </div>
    </div>
  )
}
