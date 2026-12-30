import { useCallback, useState } from 'react'
import type { CompanyStore } from '../../api/types'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { StoreReview } from './StoreReview'

export function StoresPage() {
  const { call } = useSession()
  const [showsAll, setShowsAll] = useState(false)
  const { state, reload } = useLoad(
    useCallback(() => call<CompanyStore[]>('/admin/stores'), [call]),
  )
  return (
    <>
      <h1>Magazine</h1>
      <Loaded state={state} onRetry={reload}>
        {(stores) => {
          const pending = stores.filter(({ store }) => store.status === 'PENDING')
          const shown = showsAll ? stores : pending
          return (
            <>
              <p className="row">
                <Button aria-pressed={!showsAll} onClick={() => setShowsAll(false)}>
                  De aprobat ({pending.length})
                </Button>
                <Button aria-pressed={showsAll} onClick={() => setShowsAll(true)}>
                  Toate ({stores.length})
                </Button>
              </p>
              {shown.length === 0 && (
                <p>{showsAll ? 'Nu există magazine.' : 'Niciun magazin de aprobat.'}</p>
              )}
              <ul className="list">
                {shown.map((entry) => (
                  <li key={entry.store.id}>
                    <StoreReview entry={entry} stores={stores} onChanged={reload} />
                  </li>
                ))}
              </ul>
            </>
          )
        }}
      </Loaded>
    </>
  )
}
