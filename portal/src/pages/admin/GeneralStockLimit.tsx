import { type SubmitEvent, useCallback, useState } from 'react'
import type { AppSettings } from '../../api/types'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'

export function GeneralStockLimit() {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [isSaved, setIsSaved] = useState(false)
  const { state, reload } = useLoad(
    useCallback(() => call<AppSettings>('/admin/settings'), [call]),
  )

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const days = Number(new FormData(event.currentTarget).get('days'))
    setIsSaved(false)
    void run(async () => {
      await call('/admin/settings', { method: 'PATCH', json: { highStockHours: days * 24 } })
      setIsSaved(true)
    })
  }

  return (
    <section className="card" aria-label="Stoc vechi">
      <h2>Stoc vechi</h2>
      <Loaded state={state} onRetry={reload}>
        {(settings) => (
          <form onSubmit={submit}>
            {error && <Message kind="error">{error}</Message>}
            {isSaved && <Message kind="success">Termenul a fost salvat.</Message>}
            <TextField
              label="După câte zile"
              name="days"
              type="number"
              min={1}
              max={30}
              required
              defaultValue={Math.max(1, Math.round(settings.highStockHours / 24))}
              hint="Pentru firmele fără termen propriu."
            />
            <Button type="submit" disabled={isRunning}>
              Salvează
            </Button>
          </form>
        )}
      </Loaded>
    </section>
  )
}
