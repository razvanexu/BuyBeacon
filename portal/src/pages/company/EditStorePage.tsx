import { useCallback } from 'react'
import { useNavigate, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { UserError } from '../../api/errorMessage'
import type { Store } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { StoreForm, type StoreInput } from './StoreForm'

export function EditStorePage() {
  const id = Number(useParams().id)
  const { call } = useSession()
  const navigate = useNavigate()
  const { state, reload } = useLoad(
    useCallback(async () => {
      const stores = await call<Store[]>('/company/stores')
      const store = stores.find((candidate) => candidate.id === id)
      if (!store) throw new UserError('Magazinul nu există.')
      return store
    }, [call, id]),
  )

  async function save(store: Store, input: StoreInput) {
    try {
      const saved = await call<Store>(`/company/stores/${store.id}`, {
        method: 'PUT',
        json: { ...input, version: store.version },
      })
      const notice =
        saved.version === store.version
          ? 'Nu ai schimbat nimic.'
          : `„${saved.name}” așteaptă aprobarea.`
      await navigate('/firma', { state: { notice } })
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'STORE_CHANGED') reload()
      throw failure
    }
  }

  return (
    <>
      <h1>Modifică magazinul</h1>
      <Loaded state={state} onRetry={reload}>
        {(store) => <StoreForm store={store} onSave={(input) => save(store, input)} />}
      </Loaded>
    </>
  )
}
