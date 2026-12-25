import { Outlet } from 'react-router'
import { AdminSpace } from '@/features/admin/space'

export function Component() {
  return (
    <AdminSpace>
      <Outlet />
    </AdminSpace>
  )
}
