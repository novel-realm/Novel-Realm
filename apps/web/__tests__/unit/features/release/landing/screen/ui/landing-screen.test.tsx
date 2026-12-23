import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { LandingScreen } from '@/features/release/landing/screen/ui/landing-screen'
import type { LatestReleaseResponse } from '@/lib/api/schema'
import { renderWithClient } from '../../../../../../support/render-with-client'
import { stubApi } from '../../../../../../support/stub-api'

const RELEASE: LatestReleaseResponse = {
  version: '1.11.0',
  apkUrl: 'https://github.com/novel-realm/Novel-Realm/releases/download/v1.11.0/novel-realm-1.11.0.apk',
  notesUrl: 'https://github.com/novel-realm/Novel-Realm/releases/tag/v1.11.0',
  minimumVersion: null,
}

const NO_RELEASE: LatestReleaseResponse = { version: null, apkUrl: null, notesUrl: null, minimumVersion: null }
const LATEST_RELEASE_PAGE = 'https://github.com/novel-realm/Novel-Realm/releases/latest'

function browserSpeaks(language: string) {
  vi.spyOn(window.navigator, 'language', 'get').mockReturnValue(language)
}

function addressesOf(name: RegExp) {
  return screen.getAllByRole('link', { name }).map((link) => link.getAttribute('href'))
}

beforeEach(() => {
  browserSpeaks('fr-FR')
  stubApi({ 'GET /api/releases/latest': RELEASE })
})

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('LandingScreen', () => {
  it('names the latest version and links its APK wherever it offers the download', async () => {
    renderWithClient(<LandingScreen />)

    expect(await screen.findByText('Gratuit, version 1.11.0')).toBeInTheDocument()
    expect(addressesOf(/^Télécharger/)).toEqual([RELEASE.apkUrl, RELEASE.apkUrl, RELEASE.apkUrl])
  })

  it.each([
    ['runs no release', { 'GET /api/releases/latest': NO_RELEASE }],
    ['does not answer', {}],
  ])('leads to the releases of GitHub when the server %s', async (_, answers) => {
    const fetchMock = stubApi(answers)

    renderWithClient(<LandingScreen />)
    await vi.waitFor(() => {
      expect(fetchMock).toHaveBeenCalled()
    })

    expect(await screen.findByText('Gratuit')).toBeInTheDocument()
    expect(addressesOf(/^Télécharger/)).toEqual([LATEST_RELEASE_PAGE, LATEST_RELEASE_PAGE, LATEST_RELEASE_PAGE])
  })

  it('opens in the language of the browser, in English when it has no other', () => {
    browserSpeaks('de-DE')

    renderWithClient(<LandingScreen />)

    expect(screen.getByRole('heading', { name: 'Just one more chapter.' })).toBeInTheDocument()
    expect(document.documentElement.lang).toBe('en')
  })

  it('changes its texts and its captures with the language, both ways', async () => {
    renderWithClient(<LandingScreen />)

    await userEvent.click(screen.getByRole('button', { name: 'English' }))

    expect(screen.getByRole('heading', { name: 'Just one more chapter.' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: /^The library of the app/ })).toHaveAttribute('src', expect.stringContaining('library-en-light'))
    expect(document.documentElement.lang).toBe('en')

    await userEvent.click(screen.getByRole('button', { name: 'Français' }))

    expect(screen.getByRole('heading', { name: 'Juste un dernier chapitre.' })).toBeInTheDocument()
    expect(screen.getByRole('img', { name: /^La bibliothèque de l’app/ })).toHaveAttribute(
      'src',
      expect.stringContaining('library-fr-light'),
    )
  })

  it('leads to the community from its bar and from its footer', () => {
    renderWithClient(<LandingScreen />)

    expect(addressesOf(/^Discord$/)).toEqual(['https://discord.gg/dSVEQmu8nW', 'https://discord.gg/dSVEQmu8nW'])
    expect(screen.getAllByRole('link', { name: 'GitHub' })).toHaveLength(2)
  })
})
