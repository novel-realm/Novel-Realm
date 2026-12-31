/** The space of the administrators. Its pages are in French, so are their addresses. */
const ADMIN = '/admin'

export const paths = {
  home: '/',
  privacy: '/privacy',
  admin: {
    signIn: `${ADMIN}/connexion`,
    overview: ADMIN,
    novels: `${ADMIN}/romans`,
    novel: (id: number | ':id') => `${ADMIN}/romans/${String(id)}`,
    sources: `${ADMIN}/sources`,
    source: (key: string) => `${ADMIN}/sources/${key}`,
    members: `${ADMIN}/membres`,
    member: (id: number | ':id') => `${ADMIN}/membres/${String(id)}`,
    retention: `${ADMIN}/retention`,
    discussions: `${ADMIN}/discussions`,
    moderation: `${ADMIN}/moderation`,
    moderationLog: `${ADMIN}/moderation/journal`,
    duplicates: `${ADMIN}/doublons`,
    application: `${ADMIN}/application`,
  },
} as const
