import { useState } from 'react'
import { Button } from './Button'
import { Confirmation } from './Confirmation'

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
    <Confirmation
      label={label}
      question={question}
      confirmLabel={confirmLabel}
      disabled={disabled}
      onConfirm={() => {
        setIsAsking(false)
        onConfirm()
      }}
      onCancel={() => setIsAsking(false)}
    />
  )
}
