import { act, renderHook, waitFor } from '@testing-library/react'
import { expect, test } from 'vitest'
import { useLoad } from './useLoad'

test('data stays when it cannot be loaded again, but not when other data is asked for', async () => {
  const failure = new Error('no connection')
  let answer = () => Promise.resolve('first')
  const read = () => answer()
  const { result, rerender } = renderHook(({ load }) => useLoad(load), {
    initialProps: { load: read },
  })
  await waitFor(() =>
    expect(result.current.state).toEqual({ status: 'ready', data: 'first', reloadError: null }),
  )

  answer = () => Promise.reject(failure)
  await act(() => result.current.reload())
  expect(result.current.state).toEqual({ status: 'ready', data: 'first', reloadError: failure })

  answer = () => Promise.resolve('second')
  await act(() => result.current.reload())
  expect(result.current.state).toEqual({ status: 'ready', data: 'second', reloadError: null })

  rerender({ load: () => Promise.reject(failure) })
  await waitFor(() => expect(result.current.state).toEqual({ status: 'failed', error: failure }))
})

test('an older answer does not replace a newer one', async () => {
  const answers: ((value: string) => void)[] = []
  const load = () => new Promise<string>((resolve) => answers.push(resolve))
  const { result } = renderHook(({ read }) => useLoad(read), { initialProps: { read: load } })
  act(() => void result.current.reload())

  await act(async () => {
    answers[1]?.('newer')
    await Promise.resolve()
    answers[0]?.('older')
  })

  expect(result.current.state).toMatchObject({ status: 'ready', data: 'newer' })
})
