import { defineConfig } from '@lingui/cli'

/** The texts of the admin space are written in English in the code, and translated in src/locales/fr/messages.po. */
export default defineConfig({
  sourceLocale: 'en',
  locales: ['en', 'fr'],
  fallbackLocales: false,
  compileNamespace: 'es',
  catalogs: [{ path: '<rootDir>/src/locales/{locale}/messages', include: ['<rootDir>/src'] }],
})
