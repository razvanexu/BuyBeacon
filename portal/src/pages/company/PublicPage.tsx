import type { ReactNode } from 'react'
import { COMPANY } from '../../session/sections'

export function PublicPage({ title, children }: { title: string; children: ReactNode }) {
  return (
    <main className="login">
      <title>{`${title} · BuyBeacon`}</title>
      <h1>{title}</h1>
      <p>{COMPANY.title}</p>
      {children}
    </main>
  )
}
