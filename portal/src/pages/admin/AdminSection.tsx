import { Navigate, Route, Routes } from 'react-router'
import { Layout } from '../../components/Layout'
import { SessionGate } from '../../session/SessionGate'
import { ADMIN } from '../../session/sections'
import { NotFoundPage } from '../NotFoundPage'
import { CategoriesPage } from './CategoriesPage'
import { CompaniesPage } from './CompaniesPage'
import { CompanyPage } from './CompanyPage'
import { StoresPage } from './StoresPage'

const LINKS = [
  { to: '/admin/firme', label: 'Firme' },
  { to: '/admin/magazine', label: 'Magazine' },
  { to: '/admin/categorii', label: 'Categorii' },
]

export function AdminSection() {
  return (
    <SessionGate section={ADMIN}>
      <Layout section={ADMIN} links={LINKS}>
        <Routes>
          <Route index element={<Navigate to="/admin/firme" replace />} />
          <Route path="firme" element={<CompaniesPage />} />
          <Route path="firme/:id" element={<CompanyPage />} />
          <Route path="magazine" element={<StoresPage />} />
          <Route path="categorii" element={<CategoriesPage />} />
          <Route path="*" element={<NotFoundPage home={ADMIN.path} />} />
        </Routes>
      </Layout>
    </SessionGate>
  )
}
