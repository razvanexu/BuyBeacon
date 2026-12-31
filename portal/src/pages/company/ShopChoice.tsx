import type { MapShop } from '../../api/types'
import { Message } from '../../components/Message'
import type { NearbyShops } from './useNearbyShops'
import type { KeptShop } from './useStorePlace'

interface ShopChoiceProps {
  nearby: NearbyShops
  kept: KeptShop[]
  chosen: string | undefined
  onChoose: (shopId: string, shop?: MapShop) => void
}

export function ShopChoice({ nearby, kept, chosen, onChoose }: ShopChoiceProps) {
  if (nearby.status === 'unknown') return null
  if (nearby.status === 'loading') return <p role="status">Căutăm magazinele din jur...</p>

  const shops = nearby.status === 'ready' ? nearby.shops : []
  const others = kept.filter(
    ({ shopId }, index) =>
      !shops.some((shop) => shop.shopId === shopId) &&
      kept.findIndex((other) => other.shopId === shopId) === index,
  )
  return (
    <>
      {nearby.status === 'failed' && (
        <Message kind="warning">
          Magazinele de pe hartă nu pot fi citite acum. Poți salva și așa.
        </Message>
      )}
      {(shops.length > 0 || others.length > 0) && (
        <fieldset>
          <legend>Care e magazinul tău pe hartă?</legend>
          {shops.map((shop) => (
            <ShopOption
              key={shop.shopId}
              value={shop.shopId}
              label={`${shop.name} · ${shop.distanceMeters} m`}
              isChosen={chosen === shop.shopId}
              onChoose={() => onChoose(shop.shopId, shop)}
            />
          ))}
          {others.map(({ shopId, label }) => (
            <ShopOption
              key={shopId}
              value={shopId}
              label={label}
              isChosen={chosen === shopId}
              onChoose={() => onChoose(shopId)}
            />
          ))}
          <ShopOption
            value=""
            label="Niciunul dintre ele"
            isChosen={chosen === ''}
            onChoose={() => onChoose('')}
          />
        </fieldset>
      )}
    </>
  )
}

interface ShopOptionProps {
  value: string
  label: string
  isChosen: boolean
  onChoose: () => void
}

function ShopOption({ value, label, isChosen, onChoose }: ShopOptionProps) {
  return (
    <label className="option">
      <input
        type="radio"
        name="shopId"
        value={value}
        checked={isChosen}
        onChange={onChoose}
        required
      />
      {label}
    </label>
  )
}
