import { type SubmitEvent, useRef, useState } from 'react'
import { Link } from 'react-router'
import { UserError } from '../../api/errorMessage'
import type { Manager, MapShop, Store, StorePlace } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { AddressAdvice } from './AddressAdvice'
import { AddressField } from './AddressField'
import { ManagerChoice } from './ManagerChoice'
import type { ManagerInput } from './ManagerFields'
import type { Position } from './position'
import { ShopChoice } from './ShopChoice'
import { StoreMap } from './StoreMap'
import { useAddressCheck } from './useAddressCheck'
import { useManagerChoice } from './useManagerChoice'
import { useNearbyShops } from './useNearbyShops'
import { useStorePlace } from './useStorePlace'

export interface StoreInput {
  name: string
  address: string
  latitude: number
  longitude: number
  shopId: string | null
  managerId: number | null
}

export interface StoreDraft {
  name: string
  address: string
  manager: ManagerInput | null
  place: StorePlace | null
}

interface StoreFormProps {
  store?: Store
  draft?: StoreDraft
  managers: Manager[]
  onSave: (input: StoreInput, invited: Manager | undefined) => Promise<void>
  onCancel?: () => void
}

const NO_SHOPS: MapShop[] = []

export function StoreForm({ store, draft, managers, onSave, onCancel }: StoreFormProps) {
  const { isRunning, error, run } = useAction()
  const place = useStorePlace(store, draft?.place)
  const { position, center } = place
  const nearby = useNearbyShops(position ?? center, draft?.name)
  const addressCheck = useAddressCheck()
  const [address, setAddress] = useState((store ?? draft)?.address ?? '')
  const [hasMap, setHasMap] = useState(Boolean(store ?? draft?.place))
  const manager = useManagerChoice(managers, store, draft?.manager)
  const nameInput = useRef<HTMLInputElement>(null)
  const filledName = useRef('')

  function fillName(name: string) {
    const input = nameInput.current
    if (!input || !['', filledName.current].includes(input.value)) return
    input.value = name
    filledName.current = name
  }

  function linkTo(shop: MapShop, at: Position) {
    place.chooseShop(shop, at)
    fillName(shop.name)
  }

  function changeAddress(text: string) {
    setAddress(text)
    addressCheck.forget()
  }

  function choosePosition(picked: Position) {
    place.choosePosition(picked)
    addressCheck.compare(address, picked)
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    void run(async () => {
      if (!position) {
        throw new UserError(
          hasMap ? 'Apasă pe hartă pe locul magazinului.' : 'Apasă întâi „Arată pe hartă”.',
        )
      }
      const { managerId, invited } = await manager.save(form)
      await onSave(
        {
          name: form.get('name') as string,
          address,
          ...position,
          shopId: (form.get('shopId') as string | null) || null,
          managerId,
        },
        invited,
      )
    })
  }

  return (
    <form className="card wide" onSubmit={submit}>
      <TextField
        label="Nume în aplicație"
        name="name"
        ref={nameInput}
        maxLength={255}
        required
        defaultValue={(store ?? draft)?.name}
      />
      <AddressField
        value={address}
        onChange={changeAddress}
        onSearch={() => {
          addressCheck.forget()
          return place.startSearch()
        }}
        onSearched={() => setHasMap(true)}
      />
      {hasMap && (
        <StoreMap
          position={position}
          center={center}
          shops={nearby.status === 'ready' ? nearby.shops : NO_SHOPS}
          onPick={choosePosition}
          onPickShop={(shop) => {
            choosePosition(shop)
            linkTo(shop, shop)
          }}
        />
      )}
      {addressCheck.result && (
        <AddressAdvice
          check={addressCheck.result}
          onCorrect={changeAddress}
          onKeep={addressCheck.forget}
        />
      )}
      {position && (
        <ShopChoice
          nearby={nearby}
          kept={place.keptShops}
          chosen={place.chosenShopId}
          onChoose={(shopId, shop) =>
            shop ? linkTo(shop, position) : place.chooseShopId(shopId, position)
          }
        />
      )}
      <ManagerChoice
        managers={manager.managers}
        chosen={manager.chosen}
        onChoose={manager.choose}
        draft={draft?.manager}
      />
      {store?.hasProducts && (
        <Message kind="warning">Dacă schimbi adresa sau locul, încarcă din nou produsele.</Message>
      )}
      {error && <Message kind="error">{error}</Message>}
      <div className="row">
        <Button type="submit" look="main" disabled={isRunning || nearby.status === 'loading'}>
          {isRunning ? 'Se salvează...' : 'Salvează'}
        </Button>
        {onCancel ? (
          <Button disabled={isRunning} onClick={onCancel}>
            Renunță
          </Button>
        ) : (
          <Link to="/firma">Renunță</Link>
        )}
      </div>
    </form>
  )
}
