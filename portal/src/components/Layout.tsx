import type { ReactNode } from 'react'
import { NavLink } from 'react-router'
import { useSession } from '../session/SessionContext'
import type { Section } from '../session/sections'
import { Button } from './Button'

interface LayoutProps {
  section: Section
  links: { to: string; label: string }[]
  children: ReactNode
}

export function Layout({ section, links, children }: LayoutProps) {
  const { logout } = useSession()
  return (
    <>
      <title>{`${section.title} · BuyBeacon`}</title>
      <header className="bar">
        <strong className="brand">BuyBeacon</strong>
        <span className="section">{section.title}</span>
        <nav>
          {links.map((link) => (
            <NavLink key={link.to} to={link.to} end={link.to === section.path}>
              {link.label}
            </NavLink>
          ))}
        </nav>
        <Button onClick={logout}>Deconectare</Button>
      </header>
      <main>{children}</main>
    </>
  )
}
