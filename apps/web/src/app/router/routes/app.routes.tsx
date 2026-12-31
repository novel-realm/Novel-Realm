import { redirect, type RouteObject } from 'react-router'
import { paths } from '@/lib/routing/paths.constants'
import { RouteErrorBoundary } from '../ui/route-error-boundary'
import { adminRoutes } from './admin.routes'

/**
 * Any other path leads to the public page through a loader, before anything renders: the links of the former site
 * still land somewhere.
 */
export function createRoutes(): RouteObject[] {
  return [
    {
      ErrorBoundary: RouteErrorBoundary,
      children: [
        {
          lazy: () => import('@/pages/release/public.page'),
          children: [
            { index: true, lazy: () => import('@/pages/release/landing.page') },
            { path: paths.privacy, lazy: () => import('@/pages/release/privacy.page') },
          ],
        },
        adminRoutes,
        { path: '*', loader: () => redirect(paths.home) },
      ],
    },
  ]
}
