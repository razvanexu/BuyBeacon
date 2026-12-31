import { Navigate, Route, Routes } from 'react-router'
import { ErrorBoundary } from './components/ErrorBoundary'
import { AdminSection } from './pages/admin/AdminSection'
import { CompanySection } from './pages/company/CompanySection'
import { NotFoundPage } from './pages/NotFoundPage'
import { COMPANY } from './session/sections'

export function App() {
  return (
    <ErrorBoundary>
      <Routes>
        <Route index element={<Navigate to={COMPANY.path} replace />} />
        <Route path="/firma/*" element={<CompanySection />} />
        <Route path="/admin/*" element={<AdminSection />} />
        <Route
          path="*"
          element={
            <main>
              <NotFoundPage home={COMPANY.path} />
            </main>
          }
        />
      </Routes>
    </ErrorBoundary>
  )
}
