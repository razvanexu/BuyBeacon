import type { ProductFileError, ProductRowProblem } from '../../api/types'
import { countOf } from '../../components/format'

const PROBLEMS: Record<ProductRowProblem, (value: string) => string> = {
  INVALID_NAME: (value) => (value ? `Numele „${value}” nu e valid.` : 'Lipsește numele.'),
  DUPLICATE_NAME: (value) => `„${value}” apare de mai multe ori.`,
  UNKNOWN_CATEGORY: (value) => `Nu există categoria „${value}”. O poți lăsa goală.`,
  INVALID_STOCK: (value) => `Stocul „${value}” nu e un număr întreg.`,
  TOO_MANY_VALUES: () => 'Are prea multe coloane.',
}

export function RowProblems({ error }: { error: ProductFileError }) {
  const { errorCount, rows } = error
  return (
    <div className="table">
      <table aria-label="Greșeli în fișier">
        <caption>
          {countOf(errorCount, 'greșeală', 'greșeli')}
          {errorCount > rows.length && `, primele ${rows.length} sunt mai jos`}
        </caption>
        <thead>
          <tr>
            <th scope="col">Rând</th>
            <th scope="col">Problemă</th>
          </tr>
        </thead>
        <tbody>
          {rows.map(({ row, problem, value }, index) => (
            <tr key={index}>
              <td>{row}</td>
              <td>{PROBLEMS[problem](value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
