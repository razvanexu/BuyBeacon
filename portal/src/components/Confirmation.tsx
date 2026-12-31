import { Button } from './Button'

interface ConfirmationProps {
  label: string
  question: string
  confirmLabel: string
  disabled?: boolean
  onConfirm: () => void
  onCancel: () => void
}

export function Confirmation(props: ConfirmationProps) {
  const { label, question, confirmLabel, disabled, onConfirm, onCancel } = props
  return (
    <div className="row" role="group" aria-label={label}>
      <span>{question}</span>
      <Button look="danger" disabled={disabled} onClick={onConfirm}>
        {confirmLabel}
      </Button>
      <Button autoFocus onClick={onCancel}>
        Renunță
      </Button>
    </div>
  )
}
