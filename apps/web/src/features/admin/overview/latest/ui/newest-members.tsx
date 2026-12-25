import { t } from '@lingui/core/macro'
import type { Column } from '@/components/data-table/types/data-table.types'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import { TextLink } from '@/components/text-link/ui/text-link'
import { Blank, QuietCount, QuietDuration } from '@/features/admin/frame'
import type { ApiResponse } from '@/lib/api/api.call'
import { formatAgo } from '@/lib/dates/dates.formatters'
import { formatSource } from '@/lib/format/sources.formatters'
import { paths } from '@/lib/routing/paths.constants'

const SHOWN = 6

type NewMember = ApiResponse<'/api/admin/insight/overview', 'get'>['newestMembers'][number]

/** A private profile gives the source of its first novel without the title. */
function FirstNovel({ member }: Readonly<{ member: NewMember }>) {
  if (member.firstNovelTitle !== null) return member.firstNovelTitle

  return <span className='text-muted-foreground'>{member.firstSource === null ? t`Nothing opened` : t`Title hidden`}</span>
}

const columns = (): readonly Column<NewMember>[] => [
  {
    id: 'pseudo',
    label: t`Member`,
    cut: true,
    width: '22%',
    cell: (member) => <CellLink to={paths.admin.member(member.id)}>{member.pseudo}</CellLink>,
  },
  { id: 'joinedAt', label: t`Signed up`, cell: (member) => formatAgo(member.joinedAt) },
  {
    id: 'firstNovel',
    label: t`First novel`,
    from: 'phone',
    cut: true,
    width: '34%',
    cell: (member) => <FirstNovel member={member} />,
  },
  {
    id: 'firstSource',
    label: t`Source`,
    from: 'tablet',
    cut: true,
    width: '18%',
    cell: (member) => (member.firstSource === null ? <Blank /> : formatSource(member.firstSource)),
  },
  { id: 'finishedChapters', label: t`Chapters`, align: 'end', cell: (member) => <QuietCount value={member.finishedChapters} /> },
  { id: 'readingTime', label: t`Reading time`, align: 'end', cell: (member) => <QuietDuration milliseconds={member.readingTimeMs} /> },
]

export function NewestMembers({ members }: Readonly<{ members: readonly NewMember[] }>) {
  return (
    <>
      <SectionHeading title={t`Latest sign-ups`}>
        <TextLink to={paths.admin.members} state={{ segment: 'new' }}>
          {t`All`}
        </TextLink>
      </SectionHeading>
      <DataTable
        label={t`Latest sign-ups`}
        isPlain
        isExcerpt
        pageSize={SHOWN}
        rows={members}
        rowKey={(member) => member.id}
        columns={columns()}
        empty={t`No one in this period.`}
      />
    </>
  )
}
