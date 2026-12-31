import { useCallback } from 'react'
import type { CompanyStore } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { AdminStoreCard } from './AdminStoreCard'

export function StoresPage() {
  const { call } = useSession()
  const { state, reload } = useLoad(
    useCallback(() => call<CompanyStore[]>('/admin/stores'), [call]),
  )
  return (
    <>
      <h1>Magazine</h1>
      <Loaded state={state} onRetry={reload}>
        {(stores) => (
          <>
            {stores.length === 0 && <p>Nu există magazine.</p>}
            <ul className="list">
              {stores.map((entry) => (
                <li key={entry.store.id}>
                  <AdminStoreCard entry={entry} stores={stores} onChanged={reload} />
                </li>
              ))}
            </ul>
          </>
        )}
      </Loaded>
    </>
  )
}
