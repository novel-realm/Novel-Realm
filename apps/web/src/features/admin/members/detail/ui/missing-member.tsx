import { t } from '@lingui/core/macro'
import { TextLink } from '@/components/text-link/ui/text-link'
import { AdminPage } from '@/features/admin/frame'
import { paths } from '@/lib/routing/paths.constants'

/** An address that leads to nobody: mistyped, or of an account that was deleted. */
export function MissingMember() {
  return (
    <AdminPage title={t`Not found`} parent={{ label: t`Members`, to: paths.admin.members }}>
      <p className='py-[34px] text-muted-foreground'>
        {t`This member does not exist, or their account was deleted.`} <TextLink to={paths.admin.members}>{t`View all members`}</TextLink>
      </p>
    </AdminPage>
  )
}
