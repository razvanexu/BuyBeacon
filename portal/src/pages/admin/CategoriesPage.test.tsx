import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, test } from 'vitest'
import { App } from '../../App'
import type { Category, CategoryDispute } from '../../api/types'
import { type Call, failure, json, serve } from '../../test/server'

const DISPUTES = 'GET /api/admin/product-categories/disputes?offset=0&limit=51'
const FIX = 'PUT /api/admin/product-categories/override'
const LEAVE = 'DELETE /api/admin/product-categories/override?product=lapte+de+cocos'
const VOTES = 'GET /api/admin/product-categories/votes?product=lapte+de+cocos'
const milk: Category = { id: 'fb-2-6-9', name: 'Lapte', parentName: 'Lactate' }
const drinks: Category = { id: 'fb-1', name: 'Băuturi', parentName: 'Alimentar' }
const food: Category = { id: 'fb', name: 'Alimentar', parentName: null }

function dispute(changes: Partial<CategoryDispute> = {}): CategoryDispute {
  return {
    product: 'lapte de cocos',
    category: milk,
    fixed: false,
    choices: [
      { category: milk, votes: 3 },
      { category: drinks, votes: 1 },
    ],
    ...changes,
  }
}

function open(handlers: Parameters<typeof serve>[0]) {
  const calls = serve(handlers)
  render(
    <MemoryRouter initialEntries={['/admin/categorii']}>
      <App />
    </MemoryRouter>,
  )
  return { calls, user: userEvent.setup() }
}

async function card(product = 'lapte de cocos') {
  return within(await screen.findByRole('article', { name: product }))
}

function changesIn(calls: Call[]) {
  return calls.filter((call) => call.method !== 'GET')
}

beforeEach(() => sessionStorage.setItem('session:admin', 'admin'))

describe('disputed categories', () => {
  test('are settled with one of the votes, or left to the votes again', async () => {
    let shown = dispute()
    const { calls, user } = open({
      [DISPUTES]: () => json([shown]),
      [FIX]: () => {
        shown = dispute({ category: drinks, fixed: true })
        return new Response(null, { status: 204 })
      },
      [LEAVE]: () => {
        shown = dispute()
        return new Response(null, { status: 204 })
      },
    })
    const product = await card()
    expect(product.getByText('De hotărât')).toBeInTheDocument()
    expect(product.getByText('Acum: Lapte (Lactate)')).toBeInTheDocument()
    expect(product.getByText('Lapte (Lactate): 3 voturi')).toBeInTheDocument()
    expect(product.getByText('Băuturi (Alimentar): 1 vot')).toBeInTheDocument()
    expect(product.queryByRole('button', { name: /Lasă voturile/ })).not.toBeInTheDocument()

    await user.click(product.getByRole('button', { name: 'Alege Băuturi (Alimentar)' }))

    expect(await product.findByText('Hotărât')).toBeInTheDocument()
    expect(product.getByText('Acum: Băuturi (Alimentar)')).toBeInTheDocument()
    expect(product.getByRole('button', { name: 'Alege Băuturi (Alimentar)' })).toBeDisabled()
    expect(changesIn(calls)[0]?.body).toEqual({ product: 'lapte de cocos', categoryId: 'fb-1' })

    await user.click(product.getByRole('button', { name: 'Lasă voturile să decidă' }))

    expect(await product.findByText('De hotărât')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(2)
  })

  test.each([
    [false, { method: 'DELETE', body: undefined }],
    [true, { method: 'PUT', body: { product: 'lapte de cocos', categoryId: 'fb-2-6-9' } }],
  ])('can be put back after a wrong click, settled before: %j', async (fixed, undone) => {
    let isSettled = false
    const { calls, user } = open({
      [DISPUTES]: () => json(isSettled ? [] : [dispute({ fixed })]),
      [FIX]: (call) => {
        isSettled = (call.body as { categoryId: string }).categoryId === drinks.id
        return new Response(null, { status: 204 })
      },
      [LEAVE]: () => {
        isSettled = false
        return new Response(null, { status: 204 })
      },
    })
    await user.click((await card()).getByRole('button', { name: 'Alege Băuturi (Alimentar)' }))
    const notice = await screen.findByText('„lapte de cocos” e acum la Băuturi (Alimentar).')
    await waitFor(() => expect(screen.queryByRole('article')).not.toBeInTheDocument())

    await user.click(screen.getByRole('button', { name: 'Anulează' }))

    await card()
    expect(notice).not.toBeInTheDocument()
    expect(changesIn(calls)[1]).toMatchObject(undone)
  })

  test('can get a category that nobody voted', async () => {
    let shown = dispute()
    const { calls, user } = open({
      [DISPUTES]: () => json([shown]),
      'GET /api/taxonomy/search?q=lapte+de+cocos': () => json([]),
      'GET /api/taxonomy/search?q=alimente': () => json([food]),
      [FIX]: () => {
        shown = dispute({ category: food, fixed: true })
        return new Response(null, { status: 204 })
      },
    })
    const product = await card()

    await user.click(product.getByRole('button', { name: 'Altă categorie' }))
    await user.click(product.getByRole('button', { name: 'Caută' }))
    expect(await product.findByText(/Nicio categorie găsită/)).toBeInTheDocument()
    await user.clear(product.getByLabelText('Caută o categorie'))
    await user.type(product.getByLabelText('Caută o categorie'), 'alimente')
    await user.click(product.getByRole('button', { name: 'Caută' }))
    await user.click(await product.findByRole('button', { name: 'Alege Alimentar' }))

    expect(await product.findByText('Acum: Alimentar')).toBeInTheDocument()
    expect(product.queryByLabelText('Caută o categorie')).not.toBeInTheDocument()
    expect(changesIn(calls)[0]?.body).toEqual({ product: 'lapte de cocos', categoryId: 'fb' })
  })

  test('lose a wrong vote only after a confirmation', async () => {
    let votes = [
      { userId: 12, categoryId: 'fb-2-6-9' },
      { userId: 15, categoryId: 'fb-1' },
    ]
    const { calls, user } = open({
      [DISPUTES]: () => json(votes.length > 1 ? [dispute()] : []),
      [VOTES]: () => json(votes),
      'DELETE /api/admin/product-categories/votes?product=lapte+de+cocos&userId=15': () => {
        votes = votes.filter(({ userId }) => userId !== 15)
        return new Response(null, { status: 204 })
      },
    })
    const product = await card()
    await user.click(product.getByRole('button', { name: 'Voturi' }))
    const list = within(await product.findByRole('list', { name: 'Voturi' }))
    expect(list.getByText('Utilizatorul 12: Lapte (Lactate)')).toBeInTheDocument()
    const wrong = within(list.getByText('Utilizatorul 15: Băuturi (Alimentar)').closest('li')!)

    await user.click(wrong.getByRole('button', { name: 'Șterge votul' }))
    expect(changesIn(calls)).toHaveLength(0)
    await user.click(wrong.getByRole('button', { name: 'Șterge' }))

    expect(await screen.findByText('Nu e nimic de hotărât.')).toBeInTheDocument()
    expect(changesIn(calls)).toHaveLength(1)
  })

  test('keep their state when the change is refused', async () => {
    const { user } = open({
      [DISPUTES]: () => json([dispute()]),
      [FIX]: () => failure(400, 'UNKNOWN_CATEGORY'),
    })
    const product = await card()

    await user.click(product.getByRole('button', { name: 'Alege Lapte (Lactate)' }))

    expect(await product.findByRole('alert')).toHaveTextContent('Categoria nu poate fi folosită.')
    expect(product.getByText('De hotărât')).toBeInTheDocument()
  })

  test('cannot be settled as without a category', async () => {
    const none = { id: 'na', name: 'Fără categorie', parentName: null }
    open({
      [DISPUTES]: () =>
        json([dispute({ choices: [{ category: milk, votes: 2 }, { category: none, votes: 1 }] })]),
    })
    const product = await card()

    expect(product.getByText('Fără categorie: 1 vot')).toBeInTheDocument()
    expect(product.getByRole('button', { name: 'Alege Lapte (Lactate)' })).toBeEnabled()
    expect(product.queryByRole('button', { name: 'Alege Fără categorie' })).not.toBeInTheDocument()
  })

  test('are shown 50 at a time, and an emptied page leads back', async () => {
    let many = Array.from({ length: 51 }, (_, i) => dispute({ product: `produs ${i + 1}` }))
    let showNext = () => {}
    const isAsked = new Promise<void>((resolve) => (showNext = resolve))
    const { user } = open({
      [DISPUTES]: () => json(many),
      'GET /api/admin/product-categories/disputes?offset=50&limit=51': () =>
        isAsked.then(() => json(many.slice(50))),
      [FIX]: () => {
        many = many.slice(0, 50)
        return new Response(null, { status: 204 })
      },
    })
    await card('produs 50')
    expect(screen.queryByRole('article', { name: 'produs 51' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Următoarele' }))
    expect(screen.getByText('Se încarcă...')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Următoarele' })).not.toBeInTheDocument()
    showNext()
    const last = await card('produs 51')
    expect(screen.queryByRole('button', { name: 'Următoarele' })).not.toBeInTheDocument()

    await user.click(last.getByRole('button', { name: 'Alege Lapte (Lactate)' }))
    expect(await screen.findByText('Pe pagina asta nu mai e nimic.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Înapoi' }))

    await waitFor(() => expect(screen.getAllByRole('article')).toHaveLength(50))
  })
})
