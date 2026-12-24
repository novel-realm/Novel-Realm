import { useIdParam } from '@/features/admin/frame'
import { MissingNovel } from './missing-novel'
import { NovelPage } from './novel-page'

/** The novel of the address. Another one is another page: nothing of the former stays on it. */
export function NovelScreen() {
  const id = useIdParam()

  return id === null ? <MissingNovel /> : <NovelPage key={id} id={id} />
}
