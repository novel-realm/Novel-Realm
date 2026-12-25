import { isRouteErrorResponse, useRouteError } from 'react-router'
import { Button } from '@/components/primitives/button'
import { readLanguage } from '@/lib/i18n/language.storage'

/** Kept out of the catalogs, which may be what failed to load. */
const WORDS = {
  en: { title: 'Something went wrong', body: 'The page could not be shown. Try again in a moment', reload: 'Reload the page' },
  fr: { title: 'Une erreur est survenue', body: 'La page n’a pas pu s’afficher. Réessaie dans un instant', reload: 'Recharger la page' },
}

/** What a page that failed to load or to render shows: the cause in short, and a way to try again. */
export function RouteErrorBoundary() {
  const error = useRouteError()
  const words = WORDS[readLanguage()]
  const detail = isRouteErrorResponse(error) ? `${String(error.status)} ${error.statusText}` : null

  return (
    <div className='flex min-h-screen flex-col items-center justify-center gap-4 px-6 text-center'>
      <h1 className='font-heading text-2xl font-bold tracking-tight'>{words.title}</h1>
      <p className='max-w-md text-sm text-muted-foreground'>
        {words.body}
        {detail === null ? '.' : ` (${detail}).`}
      </p>
      <Button
        onClick={() => {
          window.location.reload()
        }}
      >
        {words.reload}
      </Button>
    </div>
  )
}
