import { COMMUNITY_LINKS } from '../../links/constants/community.constants'

/** The end of every public page; `credits` name what a page shows of others. */
export function LandingFooter({ credits }: Readonly<{ credits?: string }>) {
  return (
    <footer className='mt-[clamp(56px,7vw,100px)] flex flex-wrap items-center gap-x-7.5 gap-y-1.5 border-t-[1.5px] pt-5.5 pb-8.5 text-base font-semibold'>
      {COMMUNITY_LINKS.map((link) => (
        <a key={link.name} href={link.href} className='inline-flex min-h-11 items-center underline-offset-4 hover:underline'>
          {link.name}
        </a>
      ))}
      {credits !== undefined && <p className='flex-[1_1_380px] text-sm font-medium text-muted-foreground md:text-right'>{credits}</p>}
    </footer>
  )
}
