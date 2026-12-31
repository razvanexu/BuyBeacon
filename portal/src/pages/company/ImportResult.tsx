import type { ProductImportResult } from '../../api/types'
import { countOf } from '../../components/format'
import { Message } from '../../components/Message'

const MAX_NAMES = 10

export function ImportResult({ result }: { result: ProductImportResult }) {
  const { products, withoutCategory } = result
  const hidden = withoutCategory.length - MAX_NAMES
  return (
    <>
      <Message kind="success">
        {products === 0
          ? 'Lista a fost golită.'
          : `Lista are acum ${countOf(products, 'produs', 'produse')}.`}
      </Message>
      {withoutCategory.length > 0 && (
        <Message kind="warning">
          Fără categorie: {withoutCategory.slice(0, MAX_NAMES).join(', ')}
          {hidden > 0 && ` și încă ${hidden}`}. Vor fi găsite doar după nume.
        </Message>
      )}
    </>
  )
}
