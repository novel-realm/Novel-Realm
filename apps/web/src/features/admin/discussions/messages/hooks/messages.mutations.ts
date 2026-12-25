import { useRunAction, type MessageKind } from '@/features/admin/actions'
import { call } from '@/lib/api/api.call'

/** Hides a message nobody reported. A message goes by the same kinds here and in a report. */
export function useHideMessage() {
  return useRunAction(({ kind, id }: { kind: MessageKind; id: number }) =>
    call('post', '/api/admin/moderation/messages/{kind}/{id}/hide', { path: { kind, id } }),
  )
}
