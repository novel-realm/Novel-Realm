import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { StepTable } from '@/features/admin/novels/readers/ui/step-table'
import { firstRowBy } from '../../../../../../support/first-row-by'

const early = { fromChapter: 1, toChapter: 10, members: 5, stillReading: 4, stopped: 1 }
const late = { fromChapter: 11, toChapter: 50, members: 12, stillReading: 5, stopped: 7 }
const unreached = { fromChapter: 51, toChapter: 200, members: 0, stillReading: 0, stopped: 0 }

describe('StepTable', () => {
  it.each([
    ['Chapitres', '1 à 10'],
    ['Lecteurs', '11 à 50'],
    ['Lisent encore', '11 à 50'],
    ['Arrêtés', '11 à 50'],
    ['Part d’arrêts', '11 à 50'],
  ])('sorts by « %s »', async (column, first) => {
    render(<StepTable steps={[unreached, early, late]} opened={17} />)

    expect(await firstRowBy(column)).toBe(first)
  })

  it('says that nobody opened the novel', () => {
    render(<StepTable steps={[]} opened={0} />)

    expect(screen.getByText('Personne ne l’a encore ouvert.')).toBeInTheDocument()
  })
})
