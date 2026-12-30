import { useState } from 'react'
import { Button } from './Button'

interface ConfirmButtonProps {
  label: string
  question: string
  confirmLabel: string
  disabled?: boolean
  onConfirm: () => void
}

export function ConfirmButton(props: ConfirmButtonProps) {
  const { label, question, confirmLabel, disabled, onConfirm } = props
  const [isAsking, setIsAsking] = useState(false)

  if (!isAsking) {
    return (
      <Button look="danger" disabled={disabled} onClick={() => setIsAsking(true)}>
        {label}
      </Button>
    )
  }
  return (
    <div className="row" role="group" aria-label={label}>
      <span>{question}</span>
      <Button
        look="danger"
        disabled={disabled}
        onClick={() => {
          setIsAsking(false)
          onConfirm()
        }}
      >
        {confirmLabel}
      </Button>
      <Button autoFocus onClick={() => setIsAsking(false)}>
        Renunță
      </Button>
    </div>
  )
}
