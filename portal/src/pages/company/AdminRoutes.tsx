import { Route, Routes } from 'react-router'
import { COMPANY } from '../../session/sections'
import { NotFoundPage } from '../NotFoundPage'
import { EditStorePage } from './EditStorePage'
import { ImportContext } from './ImportContext'
import { ImportPage } from './ImportPage'
import { ManagersPage } from './ManagersPage'
import { NewKeysContext, useNewKeysState } from './NewKeysContext'
import { NewStorePage } from './NewStorePage'
import { ProductsPage } from './ProductsPage'
import { StoresPage } from './StoresPage'
import { useStoreImport } from './useStoreImport'

export function AdminRoutes() {
  return (
    <NewKeysContext value={useNewKeysState()}>
      <ImportContext value={useStoreImport()}>
        <Routes>
          <Route index element={<StoresPage />} />
          <Route path="magazine/:id/produse" element={<ProductsPage />} />
          <Route path="magazin-nou" element={<NewStorePage />} />
          <Route path="mai-multe-magazine" element={<ImportPage />} />
          <Route path="magazine/:id" element={<EditStorePage />} />
          <Route path="responsabili" element={<ManagersPage />} />
          <Route path="*" element={<NotFoundPage home={COMPANY.path} />} />
        </Routes>
      </ImportContext>
    </NewKeysContext>
  )
}
