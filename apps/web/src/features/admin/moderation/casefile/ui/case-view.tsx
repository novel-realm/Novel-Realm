import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { Link } from 'react-router'
import { SectionHeading } from '@/components/section-heading/ui/section-heading'
import type { ModerationCaseDetailResponse } from '@/lib/api/schema'
import { paths } from '@/lib/routing/paths.constants'
import { KIND_LABELS, PRIVACY_NOTES } from '../constants/case-labels.constants'
import { formatCasePlace } from '../lib/case-place.formatters'
import { CaseReports } from './case-reports'
import { CaseThread } from './case-thread'
import { OtherMessages } from './other-messages'

/** What was reported, in its place, by whom, and what its author wrote elsewhere. */
export function CaseView({ open }: Readonly<{ open: ModerationCaseDetailResponse }>) {
  const { summary, novelId } = open
  const { pseudo } = summary
  const place = formatCasePlace(open)
  const note = PRIVACY_NOTES[summary.kind]

  return (
    <>
      <p className='text-muted-foreground'>{i18n.t(KIND_LABELS[summary.kind])}</p>
      <h2 className='text-[15px] font-semibold tracking-[-0.02em]'>
        {novelId === null ? (
          place
        ) : (
          <Link to={paths.admin.novel(novelId)} className='underline-offset-[3px] hover:underline'>
            {place}
          </Link>
        )}
      </h2>
      <CaseThread open={open} />
      <SectionHeading title={t`Reports`} />
      <CaseReports reports={open.reports} isOnNovel={open.novelTitle !== null} />
      {note !== undefined && <p className='pt-3 text-muted-foreground'>{i18n.t(note)}</p>}
      <div className='max-[1180px]:hidden'>
        <SectionHeading title={t`Other messages by ${pseudo}`} />
        <OtherMessages summary={summary} />
      </div>
    </>
  )
}
