import { redirect, type RouteObject } from 'react-router'
import { paths } from '@/lib/routing/paths.constants'
import { RouteErrorBoundary } from '../ui/route-error-boundary'
import { adminRoutes } from './admin.routes'

/**
 * Any other path leads to the public page through a loader, before anything renders: the links of the former site
 * still land somewhere, among them `/profil`, where the Google sign-in of the API sends the browser back.
 */
export function createRoutes(): RouteObject[] {
  return [
    {
      ErrorBoundary: RouteErrorBoundary,
      children: [
        { index: true, lazy: () => import('@/pages/release/landing.page') },
        adminRoutes,
        { path: '*', loader: () => redirect(paths.home) },
      ],
    },
  ]
}
