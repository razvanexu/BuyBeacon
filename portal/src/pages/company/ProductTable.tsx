import type { ProductAvailability, StoreProduct } from '../../api/types'
import { Badge } from '../../components/Badge'

const LOOKS: Record<ProductAvailability, { kind: 'good' | 'waiting' | 'plain'; label: string }> = {
  IN_STOCK: { kind: 'good', label: 'În stoc' },
  OLD_STOCK: { kind: 'waiting', label: 'Stoc vechi' },
  SOLD_HERE: { kind: 'plain', label: 'Vândut aici' },
}

export function ProductTable({ products }: { products: StoreProduct[] }) {
  return (
    <div className="table">
      <table aria-label="Lista de produse">
        <thead>
          <tr>
            <th scope="col">Produs</th>
            <th scope="col">Categorie</th>
            <th scope="col">Stoc</th>
            <th scope="col">În aplicație</th>
          </tr>
        </thead>
        <tbody>
          {products.map((product) => (
            <tr key={product.name}>
              <td>{product.name}</td>
              <td>
                {product.categoryName ?? <Badge kind="bad">Lipsă</Badge>}
                {product.categoryName && !product.categoryChosen && (
                  <small className="hint"> aleasă automat</small>
                )}
              </td>
              <td>{product.stock}</td>
              <td>
                <Badge kind={LOOKS[product.availability].kind}>
                  {LOOKS[product.availability].label}
                </Badge>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
