import { useCallback } from 'react'
import type { Company } from '../../api/types'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'

export function CompanyHomePage() {
  const { call } = useSession()
  const { state, reload } = useLoad(useCallback(() => call<Company>('/company/me'), [call]))
  return (
    <Loaded state={state} onRetry={reload}>
      {(company) => <h1>{company.name}</h1>}
    </Loaded>
  )
}
