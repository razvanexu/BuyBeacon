import { useEffect, useState } from 'react'
import type { MapShop } from '../../api/types'
import { useSession } from '../../session/SessionContext'
import type { Position } from './position'

export type NearbyShops =
  | { status: 'unknown' }
  | { status: 'loading' }
  | { status: 'failed' }
  | { status: 'ready'; shops: MapShop[] }

export function useNearbyShops(position: Position | null, name?: string): NearbyShops {
  const { call } = useSession()
  const [answer, setAnswer] = useState<{ place: string; shops: MapShop[] | null } | null>(null)
  const place =
    position &&
    new URLSearchParams({
      latitude: String(position.latitude),
      longitude: String(position.longitude),
      ...(name && { name }),
    }).toString()

  useEffect(() => {
    if (!place) return
    let isCurrent = true
    call<MapShop[]>(`/company/map/shops?${place}`).then(
      (shops) => isCurrent && setAnswer({ place, shops }),
      () => isCurrent && setAnswer({ place, shops: null }),
    )
    return () => {
      isCurrent = false
    }
  }, [call, place])

  if (!place) return { status: 'unknown' }
  if (answer?.place !== place) return { status: 'loading' }
  return answer.shops ? { status: 'ready', shops: answer.shops } : { status: 'failed' }
}
