import type { AddressCheck } from '../../api/types'
import { Button } from '../../components/Button'
import { Message } from '../../components/Message'

interface AddressAdviceProps {
  check: AddressCheck
  onCorrect: (address: string) => void
  onKeep: () => void
}

export function AddressAdvice({ check, onCorrect, onKeep }: AddressAdviceProps) {
  const { difference, onMap, corrected } = check
  if (difference === 'NUMBER' && corrected) {
    return (
      <Message kind="warning">
        <p>Pe hartă, aici e numărul {onMap}.</p>
        <div className="row">
          <Button onClick={() => onCorrect(corrected)}>Scrie {onMap} în adresă</Button>
          <Button onClick={onKeep}>Las adresa mea</Button>
        </div>
      </Message>
    )
  }
  if (difference === 'STREET') {
    return (
      <Message kind="warning">
        Pe hartă, aici e {onMap}. Verifică strada din adresă sau alege alt loc.
      </Message>
    )
  }
  if (difference === 'LOCALITY') {
    return (
      <Message kind="warning">
        Pe hartă, aici e {onMap}. Verifică localitatea din adresă sau alege alt loc.
      </Message>
    )
  }
  return null
}
