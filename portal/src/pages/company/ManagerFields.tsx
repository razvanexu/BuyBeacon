import type { Manager } from '../../api/types'
import { TextField } from '../../components/TextField'

export interface ManagerInput {
  name: string
  email: string
  phone: string
}

export function readManager(form: FormData): ManagerInput {
  return {
    name: form.get('managerName') as string,
    email: form.get('managerEmail') as string,
    phone: form.get('managerPhone') as string,
  }
}

interface ManagerFieldsProps {
  manager?: Manager
  draft?: ManagerInput | null
}

export function ManagerFields({ manager, draft }: ManagerFieldsProps) {
  const known = manager ?? draft
  return (
    <>
      <TextField
        label="Numele responsabilului"
        name="managerName"
        maxLength={100}
        autoComplete="off"
        required
        defaultValue={known?.name}
      />
      <TextField
        label="Emailul responsabilului"
        name="managerEmail"
        type="email"
        autoComplete="off"
        required
        defaultValue={known?.email}
        hint={
          manager
            ? 'Dacă îl schimbi, primește un link nou, iar parola veche nu mai merge.'
            : 'Primește un link ca să-și pună parola.'
        }
      />
      <TextField
        label="Telefon (opțional)"
        name="managerPhone"
        type="tel"
        maxLength={30}
        autoComplete="off"
        defaultValue={known?.phone ?? ''}
      />
    </>
  )
}
