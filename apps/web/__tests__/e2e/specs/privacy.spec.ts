import { expect, test } from '@playwright/test'

test.describe('on a small phone set to French', () => {
  test.use({ locale: 'fr-FR', viewport: { width: 320, height: 640 } })

  test('the privacy policy opens from the bottom of the public page, at its own top, and fits the screen', async ({ page }) => {
    await page.goto('/')
    await page.getByRole('link', { name: 'Confidentialité' }).click()

    await expect(page).toHaveURL('/privacy')
    await expect(page.getByRole('heading', { level: 1, name: 'Politique de confidentialité' })).toBeInViewport()
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(320)
  })
})
