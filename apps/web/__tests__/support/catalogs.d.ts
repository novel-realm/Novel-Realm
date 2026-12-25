/** The declaration of src/vite-env.d.ts, which the types of the tests do not read. */
declare module '*.po' {
  export const messages: import('@lingui/core').Messages
}
