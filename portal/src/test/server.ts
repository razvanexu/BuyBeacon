import { vi } from 'vitest'

export interface Call {
  method: string
  path: string
  token: string | null
  body: unknown
}

type Answer = Response | Error | Promise<Response>
type Handler = (call: Call) => Answer

export function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status })
}

export function failure(status: number, code: string): Response {
  return json({ error: code, code, status: String(status) }, status)
}

export function serve(handlers: Record<string, Handler>): Call[] {
  const calls: Call[] = []
  vi.stubGlobal('fetch', async (path: string, init: RequestInit) => {
    const headers = new Headers(init.headers)
    const call: Call = {
      method: init.method ?? 'GET',
      path,
      token: headers.get('Authorization')?.replace('Bearer ', '') ?? null,
      body: typeof init.body === 'string' ? JSON.parse(init.body) : init.body,
    }
    calls.push(call)
    const handler = handlers[`${call.method} ${path}`]
    if (!handler) throw new Error(`No answer prepared for ${call.method} ${path}`)
    const answer = await handler(call)
    if (answer instanceof Error) throw answer
    return answer
  })
  return calls
}
