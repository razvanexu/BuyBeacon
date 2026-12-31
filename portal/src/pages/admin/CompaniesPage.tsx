import { useCallback, useState } from 'react'
import { Link } from 'react-router'
import type { Company } from '../../api/types'
import { Badge } from '../../components/Badge'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { GeneralStockLimit } from './GeneralStockLimit'
import { NewCompanyForm } from './NewCompanyForm'

export function CompaniesPage() {
  const { call } = useSession()
  const [isAdding, setIsAdding] = useState(false)
  const [added, setAdded] = useState<Company | null>(null)
  const { state, reload } = useLoad(useCallback(() => call<Company[]>('/admin/companies'), [call]))

  return (
    <>
      <div className="row">
        <h1>Firme</h1>
        {!isAdding && (
          <Button
            look="main"
            onClick={() => {
              setAdded(null)
              setIsAdding(true)
            }}
          >
            Firmă nouă
          </Button>
        )}
      </div>
      {added && (
        <Message kind="success">
          Firma „{added.name}” a fost creată.
          {!added.passwordSet && ` Am trimis un link la ${added.email}.`}
        </Message>
      )}
      {isAdding && (
        <NewCompanyForm
          onCancel={() => setIsAdding(false)}
          onCreated={(company) => {
            setIsAdding(false)
            setAdded(company)
            void reload()
          }}
        />
      )}
      <Loaded state={state} onRetry={reload}>
        {(companies) =>
          companies.length === 0 ? (
            <p>Nu există firme.</p>
          ) : (
            <ul className="list">
              {companies.map((company) => (
                <li key={company.id} className="card">
                  <div className="row">
                    <h2>
                      <Link to={`/admin/firme/${company.id}`}>{company.name}</Link>
                    </h2>
                    {!company.enabled && <Badge kind="bad">Dezactivată</Badge>}
                    {!company.passwordSet && <Badge kind="waiting">Fără parolă încă</Badge>}
                  </div>
                  <p>{company.email}</p>
                </li>
              ))}
            </ul>
          )
        }
      </Loaded>
      <GeneralStockLimit />
    </>
  )
}
