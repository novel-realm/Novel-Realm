import { fireEvent, screen } from '@testing-library/react'
import { afterEach, expect, it, vi } from 'vitest'
import { LandingHeader } from '@/features/release/landing/header/ui/landing-header'
import { LanguageProvider } from '@/features/release/landing/language/state/language.provider'
import { renderWithClient } from '../../../../../../support/render-with-client'
import { stubApi } from '../../../../../../support/stub-api'

afterEach(() => {
  vi.unstubAllGlobals()
})

function scrollPageTo(position: number) {
  vi.stubGlobal('scrollY', position)
  fireEvent.scroll(window)
}

it('hides what passes behind the bar once the page scrolls, and lets it show again at the top', () => {
  stubApi({})
  renderWithClient(
    <LanguageProvider>
      <LandingHeader />
    </LanguageProvider>,
  )

  expect(screen.getByRole('banner')).not.toHaveClass('bg-background')

  scrollPageTo(240)
  expect(screen.getByRole('banner')).toHaveClass('bg-background')

  scrollPageTo(0)
  expect(screen.getByRole('banner')).not.toHaveClass('bg-background')
})
