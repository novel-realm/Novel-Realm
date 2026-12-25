import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { AdminPage, PageRegion } from '@/features/admin/frame'
import { GroupFilter, useScope } from '@/features/admin/scope'
import { ApplicationFigures } from '../../figures/ui/application-figures'
import { VersionTable } from '../../versions/ui/version-table'
import { applicationQuery } from '../hooks/application.queries'

/** Which versions of the app the members run, and how many let it notify them. */
export function ApplicationScreen() {
  const read = useQuery(applicationQuery(useScope().group))

  return (
    <AdminPage title={t`Application`} controls={<GroupFilter />}>
      <PageRegion read={read}>
        {(application) => (
          <>
            <ApplicationFigures application={application} />
            <SectionHeading title={t`Installed versions`} />
            <VersionTable versions={application.versions} phones={application.phones} />
          </>
        )}
      </PageRegion>
    </AdminPage>
  )
}
