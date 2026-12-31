import { useRef, useState } from 'react'
import { ApiError } from '../../api/client'
import type { AddressPlace } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'
import { TextField } from '../../components/TextField'
import { useAction } from '../../components/useAction'
import { useSession } from '../../session/SessionContext'
import type { ShowPlace } from './useStorePlace'

interface AddressFieldProps {
  value: string
  onChange: (value: string) => void
  onSearch: () => ShowPlace
  onSearched: () => void
}

export function AddressField({ value, onChange, onSearch, onSearched }: AddressFieldProps) {
  const { call } = useSession()
  const { isRunning, error, run } = useAction()
  const input = useRef<HTMLInputElement>(null)
  const [answer, setAnswer] = useState('')

  async function find() {
    if (isRunning || !input.current?.reportValidity()) return
    const query = new URLSearchParams({ text: value })
    setAnswer('')
    const showPlace = onSearch()
    await run(async () => {
      try {
        const place = await call<AddressPlace>(`/company/map/address?${query}`)
        if (showPlace(place, place.exact)) setAnswer(answerText(place))
      } catch (failure) {
        if (!(failure instanceof ApiError && failure.code === 'ADDRESS_NOT_FOUND')) throw failure
        setAnswer('Nu am găsit adresa. Apropie harta și apasă pe locul magazinului.')
      }
    })
    onSearched()
  }

  return (
    <>
      <TextField
        label="Adresă"
        name="address"
        ref={input}
        maxLength={255}
        required
        readOnly={isRunning}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        onKeyDown={(event) => {
          if (event.key !== 'Enter') return
          event.preventDefault()
          void find()
        }}
        hint="Strada, numărul, localitatea și județul."
      />
      <Button onClick={() => void find()} disabled={isRunning}>
        {isRunning ? 'Se caută...' : 'Arată pe hartă'}
      </Button>
      {error && <Message kind="error">{error}</Message>}
      {answer && <p role="status">{answer}</p>}
    </>
  )
}

function answerText({ exact, locality }: AddressPlace): string {
  if (!exact) return 'Harta e aproape de adresă. Apasă pe locul magazinului.'
  return `Am găsit adresa${locality ? ` în ${locality}` : ''}. Verifică locul pe hartă.`
}
