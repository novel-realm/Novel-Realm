import type { stubApi } from './stub-api'

/** What the page asked the stubbed API so far, such as `/api/admin/insight/novels?days=7&group=ALL`. */
export function askedUrls(api: ReturnType<typeof stubApi>): string[] {
  return api.mock.calls.map(([input]) => {
    const { pathname, search } = new URL(input instanceof Request ? input.url : String(input))

    return `${pathname}${search}`
  })
}
