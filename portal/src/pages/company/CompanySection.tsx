import { Route, Routes } from 'react-router'
import { Layout } from '../../components/Layout'
import { SessionGate } from '../../session/SessionGate'
import { COMPANY } from '../../session/sections'
import { NotFoundPage } from '../NotFoundPage'
import { CompanyHomePage } from './CompanyHomePage'

export function CompanySection() {
  return (
    <SessionGate section={COMPANY}>
      <Layout section={COMPANY} links={[]}>
        <Routes>
          <Route index element={<CompanyHomePage />} />
          <Route path="*" element={<NotFoundPage home={COMPANY.path} />} />
        </Routes>
      </Layout>
    </SessionGate>
  )
}
