import type { MessageDescriptor } from '@lingui/core'
import { msg } from '@lingui/core/macro'
import {
  BookOpen01Icon,
  Copy01Icon,
  DashboardSquare01Icon,
  Database01Icon,
  Message01Icon,
  ReloadIcon,
  Shield01Icon,
  SmartPhone01Icon,
  UserMultipleIcon,
} from '@hugeicons/core-free-icons'
import type { IconSvgElement } from '@hugeicons/react'
import { paths } from '@/lib/routing/paths.constants'

export interface Destination {
  to: string
  label: MessageDescriptor
  icon: IconSvgElement
}

interface Section {
  /** Null for the first page, which belongs to none. */
  title: MessageDescriptor | null
  destinations: readonly Destination[]
}

export const SECTIONS: readonly Section[] = [
  { title: null, destinations: [{ to: paths.admin.overview, label: msg`Overview`, icon: DashboardSquare01Icon }] },
  {
    title: msg`Reading`,
    destinations: [
      { to: paths.admin.novels, label: msg`Novels`, icon: BookOpen01Icon },
      { to: paths.admin.sources, label: msg`Sources`, icon: Database01Icon },
    ],
  },
  {
    title: msg`Community`,
    destinations: [
      { to: paths.admin.members, label: msg`Members`, icon: UserMultipleIcon },
      { to: paths.admin.retention, label: msg`Retention`, icon: ReloadIcon },
      { to: paths.admin.discussions, label: msg`Discussions`, icon: Message01Icon },
    ],
  },
  {
    title: msg`Management`,
    destinations: [
      { to: paths.admin.moderation, label: msg`Moderation`, icon: Shield01Icon },
      { to: paths.admin.duplicates, label: msg`Duplicates`, icon: Copy01Icon },
      { to: paths.admin.application, label: msg`Application`, icon: SmartPhone01Icon },
    ],
  },
]
