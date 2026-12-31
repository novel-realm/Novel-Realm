import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { openSite } from '../../../../../../support/open-site'
import { stubApi } from '../../../../../../support/stub-api'

beforeEach(() => {
  vi.spyOn(window.navigator, 'language', 'get').mockReturnValue('fr-FR')
  vi.stubGlobal('scrollTo', vi.fn())
  stubApi({})
})

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('PrivacyScreen', () => {
  it('says in the language of the browser what is kept, since when, and names the tab', async () => {
    await openSite('/privacy')

    expect(screen.getByRole('heading', { level: 1, name: 'Politique de confidentialité' })).toBeInTheDocument()
    expect(screen.getByText('31 décembre 2026')).toBeInTheDocument()
    expect(screen.getByText('Ton compte')).toBeInTheDocument()
    expect(document.title).toBe('Politique de confidentialité · Novel Realm')
  })

  it('changes with the language of the bar', async () => {
    await openSite('/privacy')

    await userEvent.click(screen.getByRole('button', { name: 'English' }))

    expect(screen.getByRole('heading', { level: 1, name: 'Privacy policy' })).toBeInTheDocument()
    expect(screen.getByText('December 31, 2026')).toBeInTheDocument()
    expect(screen.queryByText('Ton compte')).not.toBeInTheDocument()
  })
})
