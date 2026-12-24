import { i18n } from '@lingui/core'
import { t } from '@lingui/core/macro'
import { useQuery } from '@tanstack/react-query'
import { openCasesQuery } from '@/features/admin/moderation'
import { paths } from '@/lib/routing/paths.constants'
import { cn } from '@/lib/styling/class-names'
import { SECTIONS } from '../constants/navigation.constants'
import { RailLink } from './rail-link'

interface RailProps {
  /** On a wide screen, whether only the icons show. */
  isCollapsed: boolean
  /** On a narrow screen, whether the rail covers the page. */
  isOpen: boolean
  onClose: () => void
}

/** The way to every page of the admin space. */
export function Rail({ isCollapsed, isOpen, onClose }: Readonly<RailProps>) {
  const cases = useQuery({ ...openCasesQuery, refetchOnWindowFocus: true })
  const waiting = cases.data?.items.length ?? 0

  return (
    <>
      {isOpen && (
        <button
          type='button'
          aria-label={t`Close the menu`}
          className='fixed inset-0 z-15 cursor-default min-[901px]:hidden'
          onClick={onClose}
        />
      )}
      <nav
        aria-label={t`Pages`}
        className={cn(
          'overflow-x-hidden overflow-y-auto border-r bg-sidebar px-3 pt-3 pb-3.5 transition-[width] duration-150 motion-reduce:transition-none',
          isCollapsed ? 'w-[61px]' : 'w-[212px]',
          'max-[900px]:fixed max-[900px]:top-[52px] max-[900px]:bottom-0 max-[900px]:left-0 max-[900px]:z-20 max-[900px]:w-[250px]',
          isOpen ? 'max-[900px]:shadow-float' : 'max-[900px]:invisible max-[900px]:-translate-x-full',
          'max-[900px]:transition-transform',
        )}
      >
        {SECTIONS.map(({ title, destinations }) => (
          <div key={title?.id ?? 'first'}>
            {title !== null && (
              <h2
                className={cn(
                  'overflow-hidden whitespace-nowrap text-[13px] font-medium text-muted-foreground',
                  isCollapsed ? 'mx-1.5 my-2.5 h-px bg-border text-transparent' : 'px-2.5 pt-[18px] pb-1.5',
                )}
              >
                {i18n.t(title)}
              </h2>
            )}
            {destinations.map((destination) => (
              <RailLink
                key={destination.to}
                destination={destination}
                waiting={destination.to === paths.admin.moderation ? waiting : undefined}
                isCollapsed={isCollapsed}
                onNavigate={onClose}
              />
            ))}
          </div>
        ))}
      </nav>
    </>
  )
}
