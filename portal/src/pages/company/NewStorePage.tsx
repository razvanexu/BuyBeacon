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
          await navigate('/firma', { state: { notice: `„${store.name}” așteaptă aprobarea.` } })
        }}
      />
    </>
  )
}
