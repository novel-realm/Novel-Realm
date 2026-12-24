import { API_ORIGIN } from '@/lib/config/api.constants'
import { parseApiError } from './api.error'

const NO_CONTENT = 204

interface ApiRequest {
  method: string
  body?: unknown
  query?: object | undefined
  signal?: AbortSignal | undefined
}

type QueryValue = string | number | boolean | null | undefined | readonly (string | number | boolean)[]

function queryString(query: object | undefined): string {
  const search = new URLSearchParams()

  for (const [key, value] of Object.entries((query ?? {}) as Record<string, QueryValue>)) {
    const values = Array.isArray(value) ? value : [value]

    for (const item of values) {
      if (item !== null && item !== undefined) search.append(key, String(item))
    }
  }

  const encoded = search.toString()

  return encoded === '' ? '' : `?${encoded}`
}

const holdsFile = (body: object): boolean => Object.values(body).some((value) => value instanceof Blob)

/** A body holding a file goes as multipart: the browser writes its Content-Type with the boundary. */
function encodeBody(body: unknown): { body?: BodyInit; headers?: Record<string, string> } {
  if (body === undefined) return {}

  if (typeof body === 'object' && body !== null && holdsFile(body)) {
    const form = new FormData()

    for (const [name, value] of Object.entries(body)) {
      if (value instanceof Blob) form.append(name, value)
      else if (value !== undefined && value !== null) form.append(name, String(value))
    }

    return { body: form }
  }

  return { body: JSON.stringify(body), headers: { 'Content-Type': 'application/json' } }
}

/**
 * Sends one request to the API with the session cookie, and throws an ApiError when the answer is not 2xx. The API
 * renews the cookie itself, so there is no refresh to retry.
 */
async function sendRequest(path: string, request: ApiRequest): Promise<Response> {
  const encoded = encodeBody(request.body)
  const response = await fetch(`${API_ORIGIN}${path}${queryString(request.query)}`, {
    method: request.method,
    credentials: 'include',
    ...encoded,
    headers: { ...encoded.headers, 'Accept-Language': document.documentElement.lang },
    ...(request.signal === undefined ? {} : { signal: request.signal }),
  })

  if (!response.ok) {
    const body: unknown = await response.json().catch(() => null)

    throw parseApiError(response.status, body)
  }

  return response
}

/** The JSON body of a successful answer, or null for a 204. */
export async function apiFetch<T>(path: string, request: ApiRequest): Promise<T> {
  const response = await sendRequest(path, request)

  if (response.status === NO_CONTENT) return null as T

  return (await response.json()) as T
}
