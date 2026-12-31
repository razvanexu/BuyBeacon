import { useCallback } from 'react'
import { Route, Routes } from 'react-router'
import type { CompanyProfile } from '../../api/types'
import { Layout } from '../../components/Layout'
import { Loaded } from '../../components/Loaded'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { COMPANY } from '../../session/sections'
import { NotFoundPage } from '../NotFoundPage'
import { AccountContext } from './AccountContext'
import { AdminRoutes } from './AdminRoutes'
import { ProductsPage } from './ProductsPage'
import { StoresPage } from './StoresPage'

const STORES = { to: '/firma', label: 'Magazinele mele' }
const MANAGERS = { to: '/firma/responsabili', label: 'Responsabili' }

export function CompanyPages() {
  const { call } = useSession()
  const { state, reload } = useLoad(useCallback(() => call<CompanyProfile>('/company/me'), [call]))
  const isAdmin = state.status === 'ready' && state.data.role === 'ADMIN'

  return (
    <Layout section={COMPANY} links={isAdmin ? [STORES, MANAGERS] : [STORES]}>
      <Loaded state={state} onRetry={reload}>
        {(account) => (
          <AccountContext value={account}>
            {isAdmin ? (
              <AdminRoutes />
            ) : (
              <Routes>
                <Route index element={<StoresPage />} />
                <Route path="magazine/:id/produse" element={<ProductsPage />} />
                <Route path="*" element={<NotFoundPage home={COMPANY.path} />} />
              </Routes>
            )}
          </AccountContext>
        )}
      </Loaded>
    </Layout>
  )
}
