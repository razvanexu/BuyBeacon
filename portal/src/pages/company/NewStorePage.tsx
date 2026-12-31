import { useCallback } from 'react'
import { useNavigate } from 'react-router'
import type { Manager, Store } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { useImport } from './ImportContext'
import { linkSent } from './linkSent'
import { StoreForm } from './StoreForm'

export function NewStorePage() {
  const isImporting = useImport().isRunning
  return (
    <>
      <h1>Magazin nou</h1>
      {isImporting ? (
        <Message kind="info">Se adaugă magazinele din fișier. Așteaptă să se termine.</Message>
      ) : (
        <NewStore />
      )}
    </>
  )
}

function NewStore() {
  const { call } = useSession()
  const navigate = useNavigate()
  const { state, reload } = useLoad(
    useCallback(() => call<Manager[]>('/company/managers'), [call]),
  )
  return (
    <Loaded state={state} onRetry={reload}>
      {(managers) => (
        <StoreForm
          managers={managers}
          onSave={async (json, invited) => {
            const store = await call<Store>('/company/stores', { method: 'POST', json })
            const next = invited ? linkSent(invited) : 'Încarcă produsele.'
            const notice = `„${store.name}” a fost adăugat. ${next}`
            await navigate('/firma', { state: { notice } })
          }}
        />
      )}
    </Loaded>
  )
}
