import type { RouteObject } from 'react-router'
import { paths } from '@/lib/routing/paths.constants'

/** The space of the administrators. The shell lets nobody else in; the sign-in stands outside it. */
export const adminRoutes: RouteObject = {
  lazy: () => import('@/pages/admin/entry/space.page'),
  children: [
    { path: paths.admin.signIn, lazy: () => import('@/pages/admin/entry/sign-in.page') },
    {
      lazy: () => import('@/pages/admin/entry/shell.page'),
      children: [
        { path: paths.admin.overview, lazy: () => import('@/pages/admin/entry/overview.page') },
        { path: paths.admin.novels, lazy: () => import('@/pages/admin/reading/novels.page') },
        { path: paths.admin.novel(':id'), lazy: () => import('@/pages/admin/reading/novel.page') },
        { path: paths.admin.source(':source?'), lazy: () => import('@/pages/admin/reading/sources.page') },
        { path: paths.admin.members, lazy: () => import('@/pages/admin/community/members.page') },
        { path: paths.admin.member(':id'), lazy: () => import('@/pages/admin/community/member.page') },
        { path: paths.admin.retention, lazy: () => import('@/pages/admin/community/retention.page') },
        { path: paths.admin.discussions, lazy: () => import('@/pages/admin/community/discussions.page') },
        { path: paths.admin.moderation, lazy: () => import('@/pages/admin/management/moderation.page') },
        { path: paths.admin.moderationLog, lazy: () => import('@/pages/admin/management/moderation-log.page') },
        { path: paths.admin.duplicates, lazy: () => import('@/pages/admin/management/duplicates.page') },
        { path: paths.admin.application, lazy: () => import('@/pages/admin/management/application.page') },
      ],
    },
  ],
}
