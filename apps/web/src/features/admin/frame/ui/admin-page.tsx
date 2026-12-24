import { useEffect, type ReactNode } from 'react'
import { Link } from 'react-router'

interface AdminPageProps {
  title: string
  /** The page this one is a detail of. */
  parent?: { label: string; to: string } | undefined
  /** Links between the pages of one subject, beside the title. */
  tabs?: ReactNode
  /** What the page is filtered by, and what can be done on it. */
  controls?: ReactNode
  /** A page that fills the screen and scrolls by its own parts. */
  isFull?: boolean | undefined
  children: ReactNode
}

/** A page of the admin space: one line under the bar of the space for its title and its controls, and its content over the full width. */
export function AdminPage({ title, parent, tabs, controls, isFull = false, children }: Readonly<AdminPageProps>) {
  useEffect(() => {
    document.title = `${title} · Novel Realm`
  }, [title])

  return (
    <>
      <header className='flex min-h-[52px] shrink-0 items-center gap-2.5 border-b px-edge max-[680px]:flex-wrap max-[680px]:gap-y-0'>
        <h1 className='truncate text-[15px] leading-[52px] font-semibold tracking-[-0.015em] max-[900px]:flex-1'>
          {parent !== undefined && (
            <>
              <Link to={parent.to} className='font-medium text-muted-foreground hover:text-foreground'>
                {parent.label}
              </Link>
              <span aria-hidden='true' className='mx-2 font-normal text-muted-foreground/60'>
                /
              </span>
            </>
          )}
          {title}
        </h1>
        {tabs !== undefined && (
          <nav
            aria-label={title}
            className='-mb-px ml-4 flex gap-6 self-stretch max-[680px]:order-2 max-[680px]:ml-0 max-[680px]:w-full max-[680px]:gap-5'
          >
            {tabs}
          </nav>
        )}
        {controls !== undefined && (
          <div className='ml-auto flex gap-2 max-[680px]:order-2 max-[680px]:ml-0 max-[680px]:w-full max-[680px]:flex-wrap max-[680px]:pb-2.5 max-[680px]:*:flex-[1_1_40%]'>
            {controls}
          </div>
        )}
      </header>
      <main className='min-h-0 flex-1 overflow-y-auto'>{isFull ? children : <div className='px-edge pb-5'>{children}</div>}</main>
    </>
  )
}
