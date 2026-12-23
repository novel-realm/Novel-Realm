import { expect, test } from '@playwright/test'

const DOWNLOAD_ADDRESS = /^https:\/\/github\.com\/novel-realm\/Novel-Realm\/releases\//

test('the site opens on the public page, which offers the app', async ({ page }) => {
  await page.goto('/')

  await expect(page.getByRole('heading', { name: 'Just one more chapter.' })).toBeVisible()
  await expect(page.getByRole('link', { name: 'Download for Android' }).first()).toHaveAttribute('href', DOWNLOAD_ADDRESS)
})

test.describe('on a phone set to French', () => {
  test.use({ locale: 'fr-FR', viewport: { width: 390, height: 844 } })

  test('the page fits the screen and shows every capture', async ({ page }) => {
    await page.goto('/')
    await expect(page.getByRole('heading', { name: 'Juste un dernier chapitre.' })).toBeVisible()

    for (const capture of await page.getByRole('main').getByRole('img').all()) {
      if (!(await capture.isVisible())) continue

      await capture.scrollIntoViewIfNeeded()
      await expect(capture).toHaveJSProperty('complete', true)
      await expect(capture).not.toHaveJSProperty('naturalWidth', 0)
    }

    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390)
  })
})

test('any other path leads to the public page', async ({ page }) => {
  await page.goto('/profil')

  await expect(page).toHaveURL('/')
})
