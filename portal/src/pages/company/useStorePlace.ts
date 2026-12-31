import { useRef, useState } from 'react'
import type { MapShop, Store, StorePlace } from '../../api/types'
import { metersBetween, type Position, roundPosition } from './position'

const SHOP_RADIUS_METERS = 150

export type ShowPlace = (place: Position, isExact: boolean) => boolean

export interface KeptShop {
  shopId: string
  label: string
  at: Position
}

interface ShopAnswer {
  shopId: string
  at: Position
}

export function useStorePlace(store?: Store, found?: StorePlace | null) {
  const [position, setPosition] = useState<Position | null>(() => {
    if (store) return { latitude: store.latitude, longitude: store.longitude }
    return found?.exact ? roundPosition(found) : null
  })
  const [center, setCenter] = useState<Position | null>(found ?? null)
  const [answer, setAnswer] = useState<ShopAnswer | null>(
    store ? { shopId: store.shopId ?? '', at: store } : null,
  )
  const [linkedShop, setLinkedShop] = useState<KeptShop | null>(null)
  const lastChoice = useRef(0)

  function choosePosition(picked: Position) {
    lastChoice.current++
    setPosition(roundPosition(picked))
  }

  function chooseShop({ shopId, name }: MapShop, at: Position) {
    setAnswer({ shopId, at })
    setLinkedShop({ shopId, label: name, at })
  }

  function chooseShopId(shopId: string, at: Position) {
    setAnswer({ shopId, at })
  }

  function startSearch(): ShowPlace {
    const choice = ++lastChoice.current
    setCenter(null)
    setPosition(null)
    setAnswer(null)
    setLinkedShop(null)
    return (place, isExact) => {
      if (choice !== lastChoice.current) return false
      setCenter(place)
      if (isExact) setPosition(roundPosition(place))
      return true
    }
  }

  function isAround({ at }: { at: Position }) {
    return position !== null && metersBetween(position, at) <= SHOP_RADIUS_METERS
  }

  const known: KeptShop[] = []
  if (linkedShop) known.push(linkedShop)
  if (store?.shopId) known.push({ shopId: store.shopId, label: 'Cel ales până acum', at: store })

  return {
    position,
    center,
    chosenShopId: answer && isAround(answer) ? answer.shopId : undefined,
    keptShops: known.filter(isAround),
    choosePosition,
    chooseShop,
    chooseShopId,
    startSearch,
  }
}
