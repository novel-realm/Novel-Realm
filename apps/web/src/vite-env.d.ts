/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** The origin of the API, such as http://localhost:8080. */
  readonly VITE_API_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

/** A catalog of translations, compiled by the plugin of Lingui. */
declare module '*.po' {
  export const messages: import('@lingui/core').Messages
}
