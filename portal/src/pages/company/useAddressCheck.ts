import { useRef, useState } from 'react'
import type { AddressCheck } from '../../api/types'
import { useSession } from '../../session/SessionContext'
import { type Position, roundPosition } from './position'

export function useAddressCheck() {
  const { call } = useSession()
  const [result, setResult] = useState<AddressCheck | null>(null)
  const lastCheck = useRef(0)

  function forget() {
    lastCheck.current++
    setResult(null)
  }

  function compare(address: string, place: Position) {
    forget()
    if (!address.trim()) return
    const check = lastCheck.current
    const { latitude, longitude } = roundPosition(place)
    const query = new URLSearchParams({
      text: address,
      latitude: String(latitude),
      longitude: String(longitude),
    })
    call<AddressCheck>(`/company/map/address-check?${query}`).then(
      (answer) => check === lastCheck.current && setResult(answer),
      () => undefined,
    )
  }

  return { result, compare, forget }
}
