import { API_ORIGIN } from '@/lib/config/api.constants'
import { apiFetch } from './api.client'
import type { ApiMethod, ApiPath, Operation } from './api.paths'
import type { paths } from './schema'

type Json = 'application/json'

type SuccessBody<O> = O extends { responses: infer R }
  ? R extends { 200: { content: Record<Json, infer B> } }
    ? B
    : R extends { 201: { content: Record<Json, infer B> } }
      ? B
      : R extends { 202: { content: Record<Json, infer B> } }
        ? B
        : R extends { 204: unknown }
          ? null
          : never
  : never

export type ApiResponse<P extends keyof paths, M extends ApiMethod> = SuccessBody<Operation<P, M>>

type BodyOf<O> = O extends { requestBody?: never }
  ? never
  : O extends { requestBody: { content: infer C } }
    ? C[keyof C]
    : O extends { requestBody?: { content: infer C } }
      ? C[keyof C] | undefined
      : never

type QueryOf<O> = O extends { parameters: { query?: never } } ? never : O extends { parameters: { query?: infer Q } } ? Q : never

type RequiresQuery<O> = O extends { parameters: { query: unknown } } ? true : false

type PathParamsOf<O> = O extends { parameters: { path?: never } } ? never : O extends { parameters: { path: infer PP } } ? PP : never

type CallOptions<O> = { signal?: AbortSignal | undefined } & ([PathParamsOf<O>] extends [never]
  ? { path?: never }
  : { path: PathParamsOf<O> }) &
  ([QueryOf<O>] extends [never] ? { query?: never } : RequiresQuery<O> extends true ? { query: QueryOf<O> } : { query?: QueryOf<O> }) &
  ([BodyOf<O>] extends [never] ? { body?: never } : undefined extends BodyOf<O> ? { body?: BodyOf<O> } : { body: BodyOf<O> })

type Requires<O> = [PathParamsOf<O>] extends [never]
  ? RequiresQuery<O> extends true
    ? true
    : [BodyOf<O>] extends [never]
      ? false
      : undefined extends BodyOf<O>
        ? false
        : true
  : true

export type OptionsArg<O> = Requires<O> extends true ? [options: CallOptions<O>] : [options?: CallOptions<O>]

interface RawOptions {
  signal?: AbortSignal | undefined
  path?: Record<string, string | number>
  query?: object
  body?: unknown
}

/** A path of the contract with its parameters in place, such as `/api/chapters/12` for `/api/chapters/{id}`. */
function fillPath(template: string, params: Record<string, string | number> | undefined): string {
  return template.replace(/\{(\w+)\}/g, (_, key: string) => encodeURIComponent(String(params?.[key])))
}

/**
 * Calls one operation of the API's OpenAPI document: the path, the method, the path and query parameters, the body and
 * the response are all typed from `schema.d.ts`. A body holding a Blob is sent as multipart, any other as JSON.
 */
export function call<M extends ApiMethod, P extends ApiPath<M>>(
  method: M,
  path: P,
  ...args: OptionsArg<Operation<P, M>>
): Promise<ApiResponse<P, M>> {
  const options = (args[0] ?? {}) as RawOptions

  return apiFetch<ApiResponse<P, M>>(fillPath(path, options.path), {
    method: method.toUpperCase(),
    body: options.body,
    signal: options.signal,
    query: options.query,
  })
}

/** The address of a read the browser makes itself, such as the picture of an `<img>`: the cookie of the session goes with it. */
export function addressOf<P extends ApiPath<'get'>>(path: P, params: PathParamsOf<Operation<P, 'get'>>): string {
  return `${API_ORIGIN}${fillPath(path, params as Record<string, string | number>)}`
}
