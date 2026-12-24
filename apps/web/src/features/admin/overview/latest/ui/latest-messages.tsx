import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { TextLink } from '@/components/text-link/ui/text-link'
import { MessageTable } from '@/features/admin/discussions'
import { PageRegion } from '@/features/admin/frame'
import { useScope } from '@/features/admin/scope'
import { paths } from '@/lib/routing/paths.constants'
import { latestMessagesQuery } from '../hooks/latest-messages.queries'

export function LatestMessages() {
  const { days, group } = useScope()

  return (
    <>
      <SectionHeading title={t`Latest messages`}>
        <TextLink to={paths.admin.discussions}>{t`All`}</TextLink>
      </SectionHeading>
      <PageRegion read={useQuery(latestMessagesQuery({ days, group }))}>
        {({ messages }) => <MessageTable messages={messages} isBrief />}
      </PageRegion>
    </>
  )
}
