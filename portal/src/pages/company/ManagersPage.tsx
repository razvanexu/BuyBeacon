import { useCallback, useState } from 'react'
import type { Manager, Store } from '../../api/types'
import { Button } from '../../components/Button'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { linkSent } from './linkSent'
import { ManagerCard } from './ManagerCard'
import type { ManagerInput } from './ManagerFields'
import { ManagerForm } from './ManagerForm'

export function ManagersPage() {
  const { call } = useSession()
  const [isAdding, setIsAdding] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const { state, reload } = useLoad(
    useCallback(
      () => Promise.all([call<Manager[]>('/company/managers'), call<Store[]>('/company/stores')]),
      [call],
    ),
  )

  async function showChange(message: string) {
    setNotice(message)
    await reload()
  }

  async function add(input: ManagerInput) {
    const manager = await call<Manager>('/company/managers', { method: 'POST', json: input })
    setIsAdding(false)
    await showChange(linkSent(manager))
  }

  return (
    <>
      <div className="row">
        <h1>Responsabili</h1>
        {!isAdding && (
          <Button
            look="main"
            onClick={() => {
              setNotice(null)
              setIsAdding(true)
            }}
          >
            Responsabil nou
          </Button>
        )}
      </div>
      <p>Un responsabil vede doar magazinele lui și le încarcă produsele.</p>
      {notice && <Message kind="success">{notice}</Message>}
      {isAdding && <ManagerForm onSave={add} onCancel={() => setIsAdding(false)} />}
      <Loaded state={state} onRetry={reload}>
        {([managers, stores]) => (
          <>
            {managers.length === 0 && !isAdding && <p>Nu ai niciun responsabil.</p>}
            <ul className="list">
              {managers.map((manager) => (
                <li key={manager.id}>
                  <ManagerCard
                    manager={manager}
                    stores={stores.filter((store) => store.manager?.id === manager.id)}
                    onChanged={showChange}
                  />
                </li>
              ))}
            </ul>
          </>
        )}
      </Loaded>
    </>
  )
}
