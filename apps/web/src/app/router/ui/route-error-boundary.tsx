import { isRouteErrorResponse, useRouteError } from 'react-router'
import { Button } from '@/components/primitives/button'

/** What a page that failed to load or to render shows: the cause in short, and a way to try again. */
export function RouteErrorBoundary() {
  const error = useRouteError()
  const detail = isRouteErrorResponse(error) ? `${String(error.status)} ${error.statusText}` : null

  return (
    <div className='flex min-h-screen flex-col items-center justify-center gap-4 px-6 text-center'>
      <h1 className='font-heading text-2xl font-bold tracking-tight'>Une erreur est survenue</h1>
      <p className='max-w-md text-sm text-muted-foreground'>
        La page n'a pas pu s'afficher. Réessaie dans un instant{detail === null ? '.' : ` (${detail}).`}
      </p>
      <Button
        onClick={() => {
          window.location.reload()
        }}
      >
        Recharger la page
      </Button>
    </div>
  )
}
