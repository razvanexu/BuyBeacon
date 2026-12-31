import { Route, Routes } from 'react-router'
import { SessionGate } from '../../session/SessionGate'
import { COMPANY } from '../../session/sections'
import { CompanyPages } from './CompanyPages'
import { ForgottenPasswordPage } from './ForgottenPasswordPage'
import { PasswordPage } from './PasswordPage'

export function CompanySection() {
  return (
    <Routes>
      <Route path="parola" element={<PasswordPage />} />
      <Route path="parola-uitata" element={<ForgottenPasswordPage />} />
      <Route
        path="*"
        element={
          <SessionGate section={COMPANY}>
            <CompanyPages />
          </SessionGate>
        }
      />
    </Routes>
  )
}
