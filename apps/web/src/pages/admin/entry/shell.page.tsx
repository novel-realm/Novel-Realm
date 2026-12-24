import { Outlet } from 'react-router'
import { AdminShell } from '@/features/admin/shell'
import { AdminGate } from '@/modules/session'

export function Component() {
  return (
    <AdminGate>
      <AdminShell>
        <Outlet />
      </AdminShell>
    </AdminGate>
  )
}
