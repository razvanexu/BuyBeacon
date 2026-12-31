export class ApiError extends Error {
  readonly status: number
  readonly code: string | null
  readonly body: unknown

  constructor(status: number, body?: unknown) {
    super(`The request failed with status ${status}`)
    this.status = status
    this.code = codeOf(body)
    this.body = body
  }
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  json?: unknown
  file?: Blob
  answer?: 'json' | 'file'
  token?: string
}

const TIMEOUT_MS = 60_000

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', json, file, answer = 'json', token } = options
  const headers = new Headers()
  if (token) headers.set('Authorization', `Bearer ${token}`)
  if (json !== undefined) headers.set('Content-Type', 'application/json')
  if (file) headers.set('Content-Type', 'text/csv')

  const response = await fetch(`/api${path}`, {
    method,
    headers,
    body: file ?? (json === undefined ? undefined : JSON.stringify(json)),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  })
  if (response.ok && answer === 'file') return (await response.blob()) as T
  const text = await response.text()
  const body = parse(text)
  if (!response.ok || (text !== '' && body === undefined)) throw new ApiError(response.status, body)
  return body as T
}

function parse(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

function codeOf(body: unknown): string | null {
  if (typeof body !== 'object' || body === null || !('code' in body)) return null
  return typeof body.code === 'string' ? body.code : null
}
