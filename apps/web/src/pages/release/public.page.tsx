import { Outlet, ScrollRestoration } from 'react-router'
import { PublicFrame } from '@/features/release/landing'

export function Component() {
  return (
    <PublicFrame>
      <Outlet />
      <ScrollRestoration />
    </PublicFrame>
  )
}
