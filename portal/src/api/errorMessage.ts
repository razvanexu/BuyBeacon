import { ApiError } from './client'

export const SESSION_EXPIRED = 'Sesiunea a expirat. Conectează-te din nou.'

export class UserError extends Error {}

const GENERIC_MESSAGE = 'Ceva nu a mers. Încearcă din nou.'
const NO_ANSWER_MESSAGE = 'Serverul nu răspunde. Încearcă din nou.'

const MESSAGES: Record<string, string> = {
  CREDENTIALS_REQUIRED: 'Completează emailul și parola.',
  INVALID_EMAIL: 'Adresa de email nu este validă.',
  PASSWORD_TOO_SHORT: 'Parola trebuie să aibă cel puțin 8 caractere.',
  PASSWORD_TOO_LONG: 'Parola este prea lungă.',
  INVALID_CREDENTIALS: 'Email sau parolă greșită.',
  ACCOUNT_DISABLED: 'Contul este dezactivat.',
  EMAIL_NOT_CONFIRMED: 'Confirmă mai întâi adresa de email.',
  TOO_MANY_ATTEMPTS: 'Prea multe încercări. Încearcă mai târziu.',
  LOGIN_REQUIRED: SESSION_EXPIRED,
  ACCESS_DENIED: 'Contul nu are acces aici.',
  EMAIL_ALREADY_USED: 'Emailul este deja folosit.',
  INVALID_COMPANY: 'Numele firmei nu este valid.',
  INVALID_STOCK_DAYS: 'Termenul trebuie să fie între 1 și 365 de zile.',
  UNKNOWN_CATEGORY: 'Categoria nu poate fi folosită. Alege alta.',
  INVALID_SETTING: 'Valoarea nu este permisă.',
  COMPANY_NOT_FOUND: 'Firma nu mai există.',
  INVALID_LINK: 'Linkul nu mai e valabil. Cere altul.',
  FEATURE_DISABLED: 'Emailurile sunt oprite acum. Încearcă mai târziu.',
  EMAIL_UNAVAILABLE: 'Emailul nu poate fi trimis acum. Încearcă mai târziu.',
  INVALID_MANAGER: 'Numele responsabilului nu este valid.',
  INVALID_PHONE: 'Numărul de telefon nu este valid.',
  MANAGER_NOT_FOUND: 'Responsabilul nu mai există. Alege altul.',
  STORE_NOT_FOUND: 'Magazinul nu mai există.',
  STORE_CHANGED: 'Magazinul s-a schimbat între timp. Verifică-l din nou.',
  STORE_DISABLED: 'Magazinul e dezactivat și nu poate fi șters.',
  API_KEY_EXISTS: 'Magazinul are deja o cheie.',
  MAP_SHOP_NOT_NEARBY: 'Magazinul ales pe hartă nu e aproape de locul tău. Alege altul.',
  SHOP_DETAILS_UNAVAILABLE:
    'Magazinul de pe hartă nu poate fi verificat acum. Încearcă mai târziu sau alege „Niciunul dintre ele”.',
  MAP_UNAVAILABLE: 'Harta nu răspunde acum. Încearcă mai târziu.',
  STORE_ALREADY_CLAIMED: 'Magazinul ales pe hartă e deja al altei firme. Alege altul.',
  INVALID_STORE: 'Datele magazinului nu sunt valide.',
  STORE_ALREADY_ADDED: 'Ai deja un magazin legat de acest loc de pe hartă.',
  INVALID_PRODUCT_FILE: 'Fișierul nu e scris corect. Primul rând: nume;categorie;stoc. Verifică și ghilimelele.',
  EMPTY_PRODUCT_FILE: 'Fișierul nu are niciun produs.',
  PRODUCT_FILE_NOT_UTF8: 'Salvează fișierul ca „CSV UTF-8” și încarcă-l din nou.',
  PRODUCT_FILE_TOO_LARGE: 'Fișierul e prea mare. Poate avea cel mult 2.000 de produse.',
  INVALID_PRODUCT_ROWS: 'Nu s-a salvat nimic. Corectează fișierul și încarcă-l din nou.',
  NEWER_PRODUCTS_UPLOADED: 'Între timp s-a încărcat altă listă. Verific-o mai întâi.',
  NO_PRODUCTS_TO_COPY: 'Magazinul ales nu are produse.',
}

export function errorMessage(error: unknown): string {
  if (error instanceof UserError) return error.message
  if (error instanceof ApiError) {
    if (error.code) return MESSAGES[error.code] ?? GENERIC_MESSAGE
    return error.status >= 502 && error.status <= 504 ? NO_ANSWER_MESSAGE : GENERIC_MESSAGE
  }
  if (error instanceof DOMException && error.name === 'TimeoutError') return NO_ANSWER_MESSAGE
  if (error instanceof TypeError) return 'Nu s-a putut face legătura cu serverul. Verifică internetul.'
  return GENERIC_MESSAGE
}
