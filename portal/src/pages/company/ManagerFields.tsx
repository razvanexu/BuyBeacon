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

export function ManagerFields({ manager }: { manager?: Manager }) {
  return (
    <>
      <TextField
        label="Numele responsabilului"
        name="managerName"
        maxLength={100}
        autoComplete="off"
        required
        defaultValue={manager?.name}
      />
      <TextField
        label="Emailul responsabilului"
        name="managerEmail"
        type="email"
        autoComplete="off"
        required
        defaultValue={manager?.email}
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
        defaultValue={manager?.phone ?? ''}
      />
    </>
  )
}
