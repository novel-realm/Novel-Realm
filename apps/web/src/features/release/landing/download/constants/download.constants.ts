import type { Translated } from '../../language/types/language.types'

/** Where the button leads until the server names an APK: GitHub always sends this address to the latest release. */
export const LATEST_RELEASE_PAGE = 'https://github.com/novel-realm/Novel-Realm/releases/latest'

export const DOWNLOAD_COPY: Translated<{ action: string; free: string; version: (version: string) => string }> = {
  fr: {
    action: 'Télécharger pour Android',
    free: 'Gratuit',
    version: (version) => `Gratuit, version ${version}`,
  },
  en: {
    action: 'Download for Android',
    free: 'Free',
    version: (version) => `Free, version ${version}`,
  },
}
