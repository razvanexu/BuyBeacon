import { describe, expect, test } from 'vitest'
import { failure, json, serve } from '../test/server'
import { ApiError, request } from './client'
import { errorMessage } from './errorMessage'

describe('request', () => {
  test('sends the token and the JSON body', async () => {
    const calls = serve({ 'POST /api/admin/companies': () => json({ id: 1 }, 201) })

    const answer = await request('/admin/companies', {
      method: 'POST',
      json: { name: 'Firma' },
      token: 'abc',
    })

    expect(answer).toEqual({ id: 1 })
    expect(calls).toEqual([
      { method: 'POST', path: '/api/admin/companies', token: 'abc', body: { name: 'Firma' } },
    ])
  })

  test('an empty answer is fine', async () => {
    serve({ 'DELETE /api/company/stores/1': () => new Response(null, { status: 204 }) })

    await expect(request('/company/stores/1', { method: 'DELETE' })).resolves.toBeUndefined()
  })

  test('an error keeps its code and details', async () => {
    serve({ 'GET /api/company/me': () => failure(403, 'ACCOUNT_DISABLED') })

    const error = await request('/company/me').catch((failed: unknown) => failed)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 403, code: 'ACCOUNT_DISABLED' })
  })

  test('a page instead of data is an error', async () => {
    serve({ 'GET /api/company/me': () => new Response('<html></html>') })

    await expect(request('/company/me')).rejects.toBeInstanceOf(ApiError)
  })
})

describe('errorMessage', () => {
  test.each([
    [new ApiError(401, { code: 'INVALID_CREDENTIALS' }), 'Email sau parolă greșită.'],
    [new ApiError(400, { code: 'SOMETHING_NEW' }), 'Ceva nu a mers. Încearcă din nou.'],
    [new ApiError(502), 'Serverul nu răspunde. Încearcă din nou.'],
    [new ApiError(500, 'x'), 'Ceva nu a mers. Încearcă din nou.'],
    [new DOMException('', 'TimeoutError'), 'Serverul nu răspunde. Încearcă din nou.'],
    [
      new TypeError('Failed to fetch'),
      'Nu s-a putut face legătura cu serverul. Verifică internetul.',
    ],
  ])('%s', (error, message) => {
    expect(errorMessage(error)).toBe(message)
  })
})
