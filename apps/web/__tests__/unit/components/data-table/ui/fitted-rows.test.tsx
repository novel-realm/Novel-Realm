import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { FittedRows } from '@/components/data-table/ui/fitted-rows'

const HEIGHT = 796
const SCROLLED = 120

/** A page as high as `HEIGHT`, scrolled a little, whose list starts 46 pixels under its top. */
function measurePage() {
  vi.spyOn(HTMLElement.prototype, 'clientHeight', 'get').mockReturnValue(HEIGHT)
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function rectOf(this: HTMLElement) {
    return new DOMRect(0, this.tagName === 'MAIN' ? 104 : 104 + 46 - SCROLLED, 1000, 0)
  })
  vi.spyOn(HTMLElement.prototype, 'scrollTop', 'get').mockReturnValue(SCROLLED)
}

const list = <FittedRows>{(rows) => <p>{rows} lignes</p>}</FittedRows>

describe('FittedRows', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('asks for as many rows as the page shows without a scroll, wherever it is scrolled', () => {
    measurePage()
    render(<main>{list}</main>)

    expect(screen.getByText('17 lignes')).toBeInTheDocument()
  })

  it('asks for a page of rows where nothing has a size', () => {
    render(list)

    expect(screen.getByText('20 lignes')).toBeInTheDocument()
  })
})
