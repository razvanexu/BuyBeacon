import { useState } from 'react'
import { errorMessage } from '../api/errorMessage'

export function useAction() {
  const [isRunning, setIsRunning] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function run(action: () => Promise<void>): Promise<boolean> {
    setIsRunning(true)
    setError(null)
    try {
      await action()
      return true
    } catch (failure) {
      setError(errorMessage(failure))
      return false
    } finally {
      setIsRunning(false)
    }
  }

  return { isRunning, error, run }
}
