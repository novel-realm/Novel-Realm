import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { Dialog } from 'radix-ui'
import { useDeferredValue, useState, type KeyboardEvent } from 'react'
import { useNavigate } from 'react-router'
import { searchQuery } from '../hooks/search.queries'
import { searchResults } from '../lib/search-results.mappers'

const LIST_ID = 'admin-search-results'
const optionId = (index: number) => `${LIST_ID}-${String(index)}`

/** Finds a page, a member or a novel by its name. Mount it to open it. */
export function SearchPalette({ onClose }: Readonly<{ onClose: () => void }>) {
  const [words, setWords] = useState('')
  const [askedIndex, setAskedIndex] = useState(0)
  const navigate = useNavigate()
  const settled = useDeferredValue(words.trim())
  const found = useQuery(searchQuery(settled))

  const results = searchResults(settled, found.data)
  const chosen = Math.min(askedIndex, results.length - 1)

  const open = (to: string) => {
    onClose()
    void navigate(to)
  }

  const onKeyDown = (event: KeyboardEvent) => {
    const step = { ArrowDown: 1, ArrowUp: -1 }[event.key]
    const result = results[chosen]

    if (step !== undefined && results.length > 0) {
      event.preventDefault()
      setAskedIndex((chosen + step + results.length) % results.length)
    }

    if (event.key === 'Enter' && result !== undefined) open(result.to)
  }

  return (
    <Dialog.Root open onOpenChange={onClose}>
      <Dialog.Portal>
        <Dialog.Overlay className='fixed inset-0 z-30 bg-(--scrim)' />
        <Dialog.Content
          aria-describedby={undefined}
          className='fixed top-[11vh] left-1/2 z-30 w-[min(560px,calc(100vw-32px))] -translate-x-1/2 rounded-lg border bg-background shadow-float'
        >
          <Dialog.Title className='sr-only'>{t`Search`}</Dialog.Title>
          <input
            role='combobox'
            aria-label={t`A member, a novel, a page`}
            aria-expanded={results.length > 0}
            aria-controls={LIST_ID}
            aria-activedescendant={results.length > 0 ? optionId(chosen) : undefined}
            placeholder={t`A member, a novel, a page`}
            value={words}
            onChange={(event) => {
              setWords(event.target.value)
              setAskedIndex(0)
            }}
            onKeyDown={onKeyDown}
            className='h-12 w-full border-b bg-transparent px-4 text-[15px] outline-none placeholder:text-muted-foreground max-[680px]:text-base'
          />
          <div id={LIST_ID} role='listbox' aria-label={t`Results`} className='max-h-[380px] overflow-y-auto p-[5px]'>
            {results.map((result, index) => (
              // The input keeps the focus and its keys: the pointer alone reaches an option.
              // eslint-disable-next-line jsx-a11y/click-events-have-key-events -- the combobox above answers the keys
              <div
                key={result.to}
                id={optionId(index)}
                role='option'
                tabIndex={-1}
                aria-selected={index === chosen}
                onClick={() => {
                  open(result.to)
                }}
                className='flex cursor-pointer justify-between gap-3 rounded-sm px-[11px] py-[7px] hover:bg-muted aria-selected:bg-accent'
              >
                <span className='truncate'>{result.label}</span>
                <span className='shrink-0 text-muted-foreground'>{result.kind}</span>
              </div>
            ))}
          </div>
          {results.length === 0 && (
            <p className='px-4 pb-4 text-muted-foreground'>{found.isFetching ? t`Searching…` : t`Nothing by that name.`}</p>
          )}
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  )
}
