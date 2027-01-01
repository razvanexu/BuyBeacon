import { useState } from 'react'
import type { Store, StoreApiKey } from '../../api/types'
import { Button } from '../../components/Button'
import { ConfirmButton } from '../../components/ConfirmButton'
import { CopyField } from '../../components/CopyField'
import { dateTime } from '../../components/format'
import { Message } from '../../components/Message'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'
import { useNewKey } from './NewKeysContext'

interface ApiKeyCardProps {
  store: Store
  onChanged: () => Promise<void>
}

export function ApiKeyCard({ store, onChanged }: ApiKeyCardProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const { newKey, show, hide } = useNewKey(store)
  const [isStopped, setIsStopped] = useState(false)
  const path = `/company/stores/${store.id}/api-key`

  function change(action: () => Promise<void>) {
    setIsStopped(false)
    void run(async () => {
      try {
        await action()
      } catch (failure) {
        await onChanged()
        throw failure
      }
    })
  }

  function create(query = '') {
    change(async () => {
      show(await call<StoreApiKey>(path + query, { method: 'POST' }))
      await onChanged()
    })
  }

  function stop() {
    change(async () => {
      await call(path, { method: 'DELETE' })
      await onChanged()
      setIsStopped(true)
    })
  }

  function hideKey() {
    void run(async () => {
      await onChanged()
      hide()
    })
  }

  return (
    <section className="card" aria-label="Încărcare automată">
      <h3>Încărcare automată</h3>
      {error && <Message kind="error">{error}</Message>}
      {isStopped && <Message kind="success">Cheia a fost oprită.</Message>}
      {newKey ? (
        <>
          <Message kind="warning">Copiază cheia acum. Nu o mai poți vedea altă dată.</Message>
          <CopyField
            label="Cheia magazinului"
            value={newKey}
            copyLabel="Copiază cheia"
            hint="Cine are cheia poate schimba lista de produse."
          />
          <CopyField
            label="Comanda pentru program"
            value={uploadCommand(newKey)}
            copyLabel="Copiază comanda"
            hint="În Windows PowerShell, scrie curl.exe în loc de curl."
          />
          <div className="row">
            <Button look="main" disabled={isRunning} onClick={hideKey}>
              Am copiat cheia
            </Button>
          </div>
        </>
      ) : store.apiKeyCreatedAt ? (
        <>
          <p>Cheie creată: {dateTime(store.apiKeyCreatedAt)}</p>
          <div className="row">
            <ConfirmButton
              label="Cheie nouă"
              question="Cheia de acum nu va mai merge."
              confirmLabel="Înlocuiește cheia"
              disabled={isRunning}
              onConfirm={() => create('?replace=true')}
            />
            <ConfirmButton
              label="Oprește cheia"
              question="Programul nu va mai putea trimite lista."
              confirmLabel="Oprește încărcarea"
              disabled={isRunning}
              onConfirm={stop}
            />
          </div>
        </>
      ) : (
        <>
          <p>Cu o cheie, programul magazinului trimite singur lista.</p>
          <div className="row">
            <Button disabled={isRunning} onClick={() => create()}>
              Creează cheie
            </Button>
          </div>
        </>
      )}
    </section>
  )
}

function uploadCommand(key: string): string {
  const url = `${window.location.origin}/api/store/products`
  return `curl -T produse.csv -H "Content-Type: text/csv" -H "X-Api-Key: ${key}" ${url}`
}
