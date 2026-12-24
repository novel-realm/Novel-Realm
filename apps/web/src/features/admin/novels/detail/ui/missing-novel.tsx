import { t } from '@lingui/core/macro'
import { TextLink } from '@/components/text-link/ui/text-link'
import { AdminPage } from '@/features/admin/frame'
import { paths } from '@/lib/routing/paths.constants'

/** An address that leads to no novel: mistyped, or of a sheet merged into another. */
export function MissingNovel() {
  return (
    <AdminPage title={t`Not found`} parent={{ label: t`Novels`, to: paths.admin.novels }}>
      <p className='py-[34px] text-muted-foreground'>
        {t`This novel does not exist, or its entry was merged with another.`}{' '}
        <TextLink to={paths.admin.novels}>{t`See all novels`}</TextLink>
      </p>
    </AdminPage>
  )
}
