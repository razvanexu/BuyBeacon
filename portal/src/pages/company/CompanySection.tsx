import { Route, Routes } from 'react-router'
import { Layout } from '../../components/Layout'
import { SessionGate } from '../../session/SessionGate'
import { COMPANY } from '../../session/sections'
import { NotFoundPage } from '../NotFoundPage'
import { EditStorePage } from './EditStorePage'
import { NewStorePage } from './NewStorePage'
import { ProductsPage } from './ProductsPage'
import { StoresPage } from './StoresPage'

const LINKS = [{ to: '/firma', label: 'Magazinele mele' }]

export function CompanySection() {
  return (
    <SessionGate section={COMPANY}>
      <Layout section={COMPANY} links={LINKS}>
        <Routes>
          <Route index element={<StoresPage />} />
          <Route path="magazin-nou" element={<NewStorePage />} />
          <Route path="magazine/:id" element={<EditStorePage />} />
          <Route path="magazine/:id/produse" element={<ProductsPage />} />
          <Route path="*" element={<NotFoundPage home={COMPANY.path} />} />
        </Routes>
      </Layout>
    </SessionGate>
  )
}
