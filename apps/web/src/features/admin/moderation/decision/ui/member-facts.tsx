import { t } from '@lingui/core/macro'
import { Link } from 'react-router'
import { FactRows } from '@/components/fact-list/ui/fact-rows'
import type { CaseMemberResponse, SuspensionResponse } from '@/lib/api/schema'
import { formatDate } from '@/lib/dates/dates.formatters'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'

function SuspendedUntil({ suspension }: Readonly<{ suspension: SuspensionResponse | null }>) {
  if (suspension === null) return t`No`

  if (suspension.endsAt === null) return <span className='text-destructive'>{t`Permanently`}</span>

  const date = formatDate(suspension.endsAt)

  return <span className='text-destructive'>{t`Until ${date}`}</span>
}

/** Who wrote what was reported, and what the team already did about them. */
export function MemberFacts({ member }: Readonly<{ member: CaseMemberResponse }>) {
  const sanctions = formatCount(member.sanctions)

  return (
    <>
      <h2 className='mb-1.5 text-[15px] font-semibold tracking-[-0.02em] wrap-anywhere'>
        <Link to={paths.admin.member(member.id)} className='underline-offset-[3px] hover:underline'>
          {member.pseudo}
        </Link>
      </h2>
      <FactRows
        facts={[
          { label: t`Signed up`, value: formatDate(member.joinedAt) },
          { label: t`Suspended`, value: <SuspendedUntil suspension={member.suspension} /> },
          { label: t`Messages`, value: formatCount(member.messages) },
          {
            label: t`Sanctioned before`,
            value: member.sanctions === 0 ? t`Never` : <span className='text-warning'>{t`${sanctions} times`}</span>,
          },
        ]}
      />
    </>
  )
}
