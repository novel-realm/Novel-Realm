import { t } from '@lingui/core/macro'
import { Fragment } from 'react'
import { CellLink } from '@/components/data-table/ui/cell-link'
import { DataTable } from '@/components/data-table/ui/data-table'
import { Blank, QuietCount } from '@/features/admin/frame'
import type { DuplicatedNovelResponse, DuplicatedWorkResponse } from '@/lib/api/schema'
import { formatCount } from '@/lib/format/numbers.formatters'
import { paths } from '@/lib/routing/paths.constants'
import { sheetName } from '../../merge/lib/sheet-name.formatters'
import { MergeButton } from '../../merge/ui/merge-button'
import { readersApart, totalOf } from '../lib/duplicates.helpers'

function ReadersBySheet({ sheets }: Readonly<{ sheets: readonly DuplicatedWorkResponse[] }>) {
  return sheets.map((sheet, index) => (
    <Fragment key={sheet.novelId}>
      {index > 0 && <span className='text-muted-foreground'>, </span>}
      {sheetName(sheet)} <b className='font-semibold'>{formatCount(sheet.readers)}</b>
    </Fragment>
  ))
}

function Title({ novel }: Readonly<{ novel: DuplicatedNovelResponse }>) {
  const [first] = novel.works

  return first === undefined ? novel.title : <CellLink to={paths.admin.novel(first.novelId)}>{novel.title}</CellLink>
}

function Author({ novel }: Readonly<{ novel: DuplicatedNovelResponse }>) {
  const author = novel.works.find((sheet) => sheet.author !== '')?.author

  if (!novel.sameAuthor) return <span className='text-warning'>{t`Two different names`}</span>

  return author === undefined ? <Blank /> : <span className='text-muted-foreground'>{author}</span>
}

interface DuplicateTableProps {
  novels: readonly DuplicatedNovelResponse[]
  onMerge: (novel: DuplicatedNovelResponse) => void
}

/** The novels to merge, with what their readers miss while they are apart. */
export function DuplicateTable({ novels, onMerge }: Readonly<DuplicateTableProps>) {
  return (
    <DataTable
      label={t`To merge`}
      rows={novels}
      rowKey={(novel) => novel.works.map(({ novelId }) => novelId).join()}
      empty={t`No duplicated novel.`}
      columns={[
        { id: 'title', label: t`Novel`, cut: true, width: '24%', cell: (novel) => <Title novel={novel} />, sortBy: (novel) => novel.title },
        { id: 'author', label: t`Author`, cut: true, width: '14%', from: 'laptop', cell: (novel) => <Author novel={novel} /> },
        {
          id: 'readers',
          label: t`Readers by source`,
          cut: true,
          width: '30%',
          from: 'phone',
          cell: (novel) => <ReadersBySheet sheets={novel.works} />,
        },
        {
          id: 'comments',
          label: t`Comments`,
          align: 'end',
          from: 'tablet',
          cell: (novel) => <QuietCount value={totalOf(novel, 'comments')} />,
          sortBy: (novel) => totalOf(novel, 'comments'),
        },
        {
          id: 'reviews',
          label: t`Reviews`,
          align: 'end',
          from: 'tablet',
          cell: (novel) => <QuietCount value={totalOf(novel, 'reviews')} />,
          sortBy: (novel) => totalOf(novel, 'reviews'),
        },
        {
          id: 'apart',
          label: t`Set apart`,
          align: 'end',
          cell: (novel) =>
            readersApart(novel) === 0 ? <Blank /> : <b className='font-semibold text-warning'>{formatCount(readersApart(novel))}</b>,
          sortBy: readersApart,
        },
        {
          id: 'merge',
          label: '',
          align: 'end',
          width: '110px',
          cell: (novel) => (
            <MergeButton
              title={novel.title}
              onClick={() => {
                onMerge(novel)
              }}
            />
          ),
        },
      ]}
    />
  )
}
