import { t } from '@lingui/core/macro'
import { useState, type ReactNode } from 'react'
import { TabBar } from '@/components/tab-bar/ui/tab-bar'
import { MergeNovelButton } from '@/features/admin/duplicates'
import type { NovelInsightDetailResponse } from '@/lib/api/schema'
import { ReaderTable } from '../../readers/ui/reader-table'
import { ReviewTable } from '../../readers/ui/review-table'
import { StepTable } from '../../readers/ui/step-table'
import { sheetsOf } from '../../sheets/lib/sheets.mappers'
import { SheetTable } from '../../sheets/ui/sheet-table'
import { ChapterTable } from '../../table/ui/chapter-table'

type Section = 'steps' | 'chapters' | 'readers' | 'reviews' | 'sheets'

/** Who reads a novel, what they say of it, and where it comes from. */
export function NovelSections({ novel }: Readonly<{ novel: NovelInsightDetailResponse }>) {
  const [section, setSection] = useState<Section>('steps')
  const { steps, openedMembers, commentedChapters, readers, chapters, reviews } = novel

  const sheets = sheetsOf(novel.sheets)
  const isDuplicated = sheets.length > 1
  const origin = isDuplicated
    ? { label: t`Entries`, rows: sheets }
    : { label: t`Sources`, rows: novel.sheets.flatMap((edition) => sheetsOf([edition])) }
  const notes: Partial<Record<Section, ReactNode>> = {
    steps: <span className='text-muted-foreground'>{t`Stopped: not opened for 14 days`}</span>,
    sheets: isDuplicated ? <MergeNovelButton novelId={novel.novelId} /> : undefined,
  }

  return (
    <div className='mt-3.5'>
      <TabBar<Section>
        label={t`What is known of its readers`}
        tabs={[
          { id: 'steps', label: t`Where they are` },
          { id: 'chapters', label: t`Commented chapters`, count: commentedChapters.length },
          { id: 'readers', label: t`Readers`, count: readers.length },
          { id: 'reviews', label: t`Reviews`, count: reviews.length },
          { id: 'sheets', label: origin.label, count: origin.rows.length },
        ]}
        value={section}
        onChange={setSection}
      >
        {notes[section]}
      </TabBar>
      {section === 'steps' && <StepTable steps={steps} opened={openedMembers} />}
      {section === 'chapters' && <ChapterTable chapters={commentedChapters} hasNovel={false} />}
      {section === 'readers' && <ReaderTable readers={readers} chapters={chapters} />}
      {section === 'reviews' && <ReviewTable reviews={reviews} />}
      {section === 'sheets' && <SheetTable label={origin.label} sheets={origin.rows} hasDiscussion={isDuplicated} />}
    </div>
  )
}
