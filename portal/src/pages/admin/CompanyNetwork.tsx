import type { CompanyStore, Manager } from '../../api/types'
import { Badge } from '../../components/Badge'
import { AdminStoreCard } from './AdminStoreCard'

interface CompanyNetworkProps {
  companyId: number
  stores: CompanyStore[]
  managers: Manager[]
  onChanged: () => Promise<void>
}

export function CompanyNetwork({ companyId, stores, managers, onChanged }: CompanyNetworkProps) {
  const own = stores.filter((entry) => entry.companyId === companyId)
  return (
    <>
      <section aria-label="Responsabili">
        <h2>Responsabili ({managers.length})</h2>
        <ul className="list">
          {managers.map((manager) => (
            <li key={manager.id} className="card">
              <div className="row">
                <h3>{manager.name}</h3>
                {!manager.enabled && <Badge kind="bad">Dezactivat</Badge>}
                {!manager.passwordSet && <Badge kind="waiting">Fără parolă încă</Badge>}
              </div>
              <p>{[manager.email, manager.phone].filter(Boolean).join(' · ')}</p>
            </li>
          ))}
        </ul>
      </section>
      <section aria-label="Magazine">
        <h2>Magazine ({own.length})</h2>
        <ul className="list">
          {own.map((entry) => (
            <li key={entry.store.id}>
              <AdminStoreCard entry={entry} stores={stores} onChanged={onChanged} />
            </li>
          ))}
        </ul>
      </section>
    </>
  )
}
