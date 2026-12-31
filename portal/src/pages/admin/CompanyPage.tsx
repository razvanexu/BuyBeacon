import { type SubmitEvent, useCallback, useState } from 'react'
import { Link, useParams } from 'react-router'
import { UserError } from '../../api/errorMessage'
import type { Company, CompanyStore, Manager } from '../../api/types'
import { Badge } from '../../components/Badge'
import { Button } from '../../components/Button'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { CompanyAccount } from './CompanyAccount'
import { CompanyNetwork } from './CompanyNetwork'

export function CompanyPage() {
  const id = Number(useParams().id)
  const { call } = useSession()
  const { state, reload } = useLoad(
    useCallback(async () => {
      const companies = await call<Company[]>('/admin/companies')
      const company = companies.find((candidate) => candidate.id === id)
      if (!company) throw new UserError('Firma nu există.')
      return company
    }, [call, id]),
  )
  const network = useLoad(
    useCallback(
      () =>
        Promise.all([
          call<CompanyStore[]>('/admin/stores'),
          call<Manager[]>(`/admin/companies/${id}/managers`),
        ]),
      [call, id],
    ),
  )

  async function refresh() {
    await Promise.all([reload(), network.reload()])
  }

  return (
    <>
      <p>
        <Link to="/admin/firme">Înapoi la firme</Link>
      </p>
      <Loaded state={state} onRetry={reload}>
        {(company) => (
          <>
            <CompanyDetails company={company} onChanged={refresh} />
            <Loaded state={network.state} onRetry={network.reload}>
              {([stores, managers]) => (
                <CompanyNetwork
                  companyId={company.id}
                  stores={stores}
                  managers={managers}
                  onChanged={network.reload}
                />
              )}
            </Loaded>
          </>
        )}
      </Loaded>
    </>
  )
}

interface CompanyDetailsProps {
  company: Company
  onChanged: () => Promise<void>
}

function CompanyDetails({ company, onChanged }: CompanyDetailsProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const [saved, setSaved] = useState<string | null>(null)

  function save(json: object, message: string) {
    setSaved(null)
    return run(async () => {
      await call(`/admin/companies/${company.id}`, { method: 'PATCH', json })
      setSaved(message)
      await onChanged()
    })
  }

  function saveDetails(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const json = { name: form.get('name'), stockDays: Number(form.get('stockDays')) }
    void save(json, 'Datele au fost salvate.')
  }

  async function showChange(notice: string) {
    setSaved(notice)
    await onChanged()
  }

  return (
    <>
      <div className="row">
        <h1>{company.name}</h1>
        {!company.enabled && <Badge kind="bad">Dezactivată</Badge>}
        {!company.passwordSet && <Badge kind="waiting">Fără parolă încă</Badge>}
      </div>
      {error && <Message kind="error">{error}</Message>}
      {saved && <Message kind="success">{saved}</Message>}
      <form className="card" onSubmit={saveDetails} aria-label="Datele firmei">
        <TextField
          label="Nume"
          name="name"
          maxLength={255}
          required
          defaultValue={company.name}
        />
        <TextField
          label="Stoc vechi după (zile)"
          name="stockDays"
          type="number"
          min={1}
          max={365}
          defaultValue={company.stockDays ?? ''}
          hint="Gol: termenul general."
        />
        <Button type="submit" look="main" disabled={isRunning}>
          Salvează
        </Button>
      </form>
      <CompanyAccount company={company} onChanged={showChange} />
      {company.enabled ? (
        <ConfirmButton
          label="Dezactivează firma"
          question="Magazinele ei dispar din aplicație."
          confirmLabel="Dezactivează"
          disabled={isRunning}
          onConfirm={() => void save({ enabled: false }, 'Firma a fost dezactivată.')}
        />
      ) : (
        <Button
          disabled={isRunning}
          onClick={() => void save({ enabled: true }, 'Firma a fost activată.')}
        >
          Activează firma
        </Button>
      )}
    </>
  )
}
