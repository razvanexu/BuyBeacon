import { useNavigate } from 'react-router'
import type { Store } from '../../api/types'
import { useSession } from '../../session/SessionContext'
import { StoreForm } from './StoreForm'

export function NewStorePage() {
  const { call } = useSession()
  const navigate = useNavigate()
  return (
    <>
      <h1>Magazin nou</h1>
      <StoreForm
        onSave={async (json) => {
          const store = await call<Store>('/company/stores', { method: 'POST', json })
          const notice = `„${store.name}” a fost adăugat. Încarcă produsele.`
          await navigate('/firma', { state: { notice } })
        }}
      />
    </>
  )
}
