import { useState, type ReactNode } from 'react'
import { ScopeProvider } from '@/features/admin/scope'
import { ShellHeader } from '../../header/ui/shell-header'
import { useRail } from '../../navigation/hooks/use-rail'
import { Rail } from '../../navigation/ui/rail'
import { SearchPalette } from '../../search/ui/search-palette'
import { useControlKeys } from '../hooks/use-control-keys'

/** The bar over every page and the rail beside it, with what the pages share: the period and the group. */
export function AdminShell({ children }: Readonly<{ children: ReactNode }>) {
  const rail = useRail()
  const [isSearching, setSearching] = useState(false)

  const openSearch = () => {
    rail.close()
    setSearching(true)
  }

  useControlKeys({ k: openSearch, b: rail.toggle })

  return (
    <ScopeProvider>
      <div className='grid h-dvh grid-cols-[auto_minmax(0,1fr)] grid-rows-[52px_minmax(0,1fr)] overflow-hidden max-[900px]:grid-cols-1'>
        <ShellHeader isRailWhole={rail.isWhole} onRail={rail.toggle} onSearch={openSearch} />
        <Rail isCollapsed={rail.isCollapsed} isOpen={rail.isOpen} onClose={rail.close} />
        <div className='flex min-h-0 min-w-0 flex-col'>{children}</div>
      </div>
      {isSearching && (
        <SearchPalette
          onClose={() => {
            setSearching(false)
          }}
        />
      )}
    </ScopeProvider>
  )
}
