import { t } from '@lingui/core/macro'
import { FactStrip } from '@/components/fact-list/ui/fact-strip'
import { formatAgo, formatDate, formatShortDate } from '@/lib/dates/dates.formatters'
import { formatLanguage, formatSource } from '@/lib/format/sources.formatters'
import { TeamSelect } from '../../supervision/ui/team-select'
import { MemberStatus } from '../../table/ui/member-status'
import type { MemberDetail } from '../types/member-detail.types'

function formatNotifications(notificationsEnabled: boolean | null): string {
  if (notificationsEnabled === null) return t`No phone`

  return notificationsEnabled ? t`On` : t`Off`
}

/** The status of a member and, for a suspension, how long it still lasts. */
function Standing({ member, suspension }: Readonly<Pick<MemberDetail, 'member' | 'suspension'>>) {
  if (suspension === null) return <MemberStatus status={member.status} />

  const endDate = suspension.endsAt === null ? null : formatShortDate(suspension.endsAt)

  return <span className='text-destructive'>{endDate === null ? t`Suspended permanently` : t`Suspended until ${endDate}`}</span>
}

/** Who a member is, in one line. */
export function MemberFacts({ detail }: Readonly<{ detail: MemberDetail }>) {
  const { member, sources, suspension } = detail

  return (
    <FactStrip
      facts={[
        { label: t`Status`, value: <Standing member={member} suspension={suspension} /> },
        { label: t`Signed up on`, value: formatDate(member.joinedAt) },
        { label: t`Last visit`, value: formatAgo(member.lastSeenAt) },
        { label: t`Version`, value: member.appVersion ?? t`Unknown` },
        { label: t`Language`, value: formatLanguage(detail.language) },
        { label: t`Sources`, value: sources.length === 0 ? t`None` : sources.map(formatSource).join(', ') },
        { label: t`Notifications`, value: formatNotifications(detail.notificationsEnabled) },
        { label: t`Profile`, value: member.privateProfile ? t`Private` : t`Public` },
        { label: t`Group`, value: <TeamSelect memberId={member.id} pseudo={member.pseudo} isTeam={detail.team} /> },
      ]}
    />
  )
}
