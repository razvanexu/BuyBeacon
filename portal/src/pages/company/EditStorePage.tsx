import { useCallback } from 'react'
import { useNavigate, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import type { Store } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { findStore } from './findStore'
import { StoreForm, type StoreInput } from './StoreForm'

function noticeAfter(store: Store, saved: Store) {
  if (saved.version === store.version) return 'Nu ai schimbat nimic.'
  const next = saved.hasProducts && saved.productsOutdated ? ' Încarcă din nou produsele.' : ''
  return `„${saved.name}” a fost salvat.${next}`
}

export function EditStorePage() {
  const id = Number(useParams().id)
  const { call } = useSession()
  const navigate = useNavigate()
  const { state, reload } = useLoad(
    useCallback(async () => findStore(await call<Store[]>('/company/stores'), id), [call, id]),
  )

  async function save(store: Store, input: StoreInput) {
    try {
      const saved = await call<Store>(`/company/stores/${store.id}`, {
        method: 'PUT',
        json: { ...input, version: store.version },
      })
      await navigate('/firma', { state: { notice: noticeAfter(store, saved) } })
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'STORE_CHANGED') await reload()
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
