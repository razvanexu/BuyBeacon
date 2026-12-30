import { Link } from 'react-router'

export function NotFoundPage({ home }: { home: string }) {
  return (
    <>
      <h1>Pagina nu există</h1>
      <Link to={home}>Înapoi la prima pagină</Link>
    </>
  )
}
