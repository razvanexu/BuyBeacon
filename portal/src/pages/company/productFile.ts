import { UserError } from '../../api/errorMessage'

const MAX_BYTES = 1_000_000

export async function readProductFile(file: File): Promise<Blob> {
  if (file.size > MAX_BYTES) {
    throw new UserError('Fișierul e prea mare. Poate avea cel mult 2.000 de produse.')
  }
  try {
    return new Blob([await file.arrayBuffer()])
  } catch {
    throw new UserError('Fișierul nu poate fi citit. Alege-l din nou.')
  }
}
