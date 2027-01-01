import { useCallback, useState } from 'react'
import { ApiError } from '../../api/client'
import type {
  ProductFileError,
  ProductImportResult,
  Store,
  StoreProduct,
  StoreProducts as StoreProductList,
} from '../../api/types'
import { Button } from '../../components/Button'
import { Confirmation } from '../../components/Confirmation'
import { countOf } from '../../components/format'
import { Loaded } from '../../components/Loaded'
import { Message } from '../../components/Message'
import { saveFile } from '../../components/saveFile'
import { useAction } from '../../components/useAction'
import { useLoad } from '../../components/useLoad'
import { useSession } from '../../session/SessionContext'
import { useAccount } from './AccountContext'
import { ApiKeyCard } from './ApiKeyCard'
import { ImportResult } from './ImportResult'
import { ProductCopy } from './ProductCopy'
import { ProductTable } from './ProductTable'
import { ProductUpload } from './ProductUpload'
import { readProductFile } from './productFile'
import { RowProblems } from './RowProblems'

const LIST_CHANGED = ['STORE_CHANGED', 'NEWER_PRODUCTS_UPLOADED']

interface StoreProductsProps {
  store: Store
  stores: Store[]
  onChanged: () => Promise<void>
}

export function StoreProducts({ store, stores, onChanged }: StoreProductsProps) {
  const { call } = useSession()
  const isAdmin = useAccount().role === 'ADMIN'
  const { isRunning, error, run } = useAction()
  const [result, setResult] = useState<ProductImportResult | null>(null)
  const [fileError, setFileError] = useState<ProductFileError | null>(null)
  const [emptyFile, setEmptyFile] = useState<Blob | null>(null)
  const path = `/company/stores/${store.id}/products`
  const { state, reload } = useLoad(
    useCallback(() => call<StoreProductList>(path), [call, path]),
  )

  function start(action: () => Promise<void>) {
    setResult(null)
    setFileError(null)
    setEmptyFile(null)
    return run(action)
  }

  async function refresh() {
    await Promise.all([reload(), onChanged()])
  }

  async function save(change: () => Promise<ProductImportResult>) {
    try {
      setResult(await change())
      await refresh()
    } catch (failure) {
      const code = failure instanceof ApiError ? failure.code : null
      if (failure instanceof ApiError && code === 'INVALID_PRODUCT_ROWS') {
        setFileError(failure.body as ProductFileError)
      }
      if (code === null || LIST_CHANGED.includes(code)) await refresh()
      throw failure
    }
  }

  function upload(chosen: File, seen: StoreProductList) {
    return start(async () => {
      const file = await readProductFile(chosen)
      try {
        await save(() => call(`${path}?${versionOf(seen)}`, { method: 'PUT', file }))
      } catch (failure) {
        const isEmpty = failure instanceof ApiError && failure.code === 'EMPTY_PRODUCT_FILE'
        if (isEmpty && seen.products.length > 0) setEmptyFile(file)
        throw failure
      }
    })
  }

  function removeAll(file: Blob, seen: StoreProductList) {
    const query = versionOf(seen, { removeAll: 'true' })
    return start(() => save(() => call(`${path}?${query}`, { method: 'PUT', file })))
  }

  function copy(fromStoreId: string, seen: StoreProductList) {
    const query = versionOf(seen, { from: fromStoreId })
    return start(() => save(() => call(`${path}/copy?${query}`, { method: 'POST' })))
  }

  function download() {
    return start(async () => {
      saveFile(await call<Blob>(`${path}/file`, { answer: 'file' }), `Produse ${store.name}.csv`)
    })
  }

  return (
    <section aria-label="Produse">
      <h2>Produse</h2>
      <Loaded state={state} onRetry={reload}>
        {(list) => (
          <>
            {store.productsOutdated && list.products.length > 0 && (
              <Message kind="warning">
                Magazinul s-a mutat, așa că produsele nu mai apar în aplicație. Încarcă lista din
                nou.
              </Message>
            )}
            {!store.productsOutdated && list.products.some(isOld) && (
              <Message kind="warning">Ai stoc vechi. Încarcă lista cu stocul de acum.</Message>
            )}
            {error && <Message kind="error">{error}</Message>}
            {fileError && <RowProblems error={fileError} />}
            {result && <ImportResult result={result} />}
            <div className="card">
              <ProductUpload
                disabled={isRunning}
                onUpload={(file) => upload(file, list)}
              />
              {emptyFile && (
                <Confirmation
                  label="Golește lista"
                  question="Ștergi toată lista de produse?"
                  confirmLabel="Șterge lista"
                  disabled={isRunning}
                  onConfirm={() => void removeAll(emptyFile, list)}
                  onCancel={() => setEmptyFile(null)}
                />
              )}
              <div className="row">
                <Button disabled={isRunning} onClick={() => void download()}>
                  {list.products.length > 0 ? 'Descarcă lista' : 'Descarcă un model'}
                </Button>
              </div>
              <ProductCopy
                stores={stores.filter((other) => other.id !== store.id && other.hasProducts)}
                hasProducts={list.products.length > 0}
                disabled={isRunning}
                onCopy={(fromStoreId) => void copy(fromStoreId, list)}
              />
            </div>
            {isAdmin && <ApiKeyCard store={store} onChanged={onChanged} />}
            {list.products.length === 0 ? (
              <p>Magazinul nu are produse.</p>
            ) : (
              <>
                <p>{countOf(list.products.length, 'produs', 'produse')}</p>
                <ProductTable products={list.products} />
              </>
            )}
          </>
        )}
      </Loaded>
    </section>
  )
}

function versionOf(list: StoreProductList, more?: Record<string, string>): URLSearchParams {
  const { locationVersion, productsUploadedAt } = list
  return new URLSearchParams({
    locationVersion: String(locationVersion),
    ...(productsUploadedAt && { productsUploadedAt }),
    ...more,
  })
}

function isOld(product: StoreProduct): boolean {
  const isLowStockHidden = product.availability === 'SOLD_HERE' && (product.stock ?? 0) > 0
  return product.availability === 'OLD_STOCK' || isLowStockHidden
}
