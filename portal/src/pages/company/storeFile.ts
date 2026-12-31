import { UserError } from '../../api/errorMessage'
import type { ManagerInput } from './ManagerFields'

interface StoreText {
  name: string
  address: string
}

export interface StoreRow extends StoreText {
  row: number
  manager: ManagerInput | null
}

export interface StoreRowProblem {
  row: number
  problem: string
}

const COLUMNS = ['magazin', 'adresa', 'cod postal', 'responsabil', 'email', 'telefon'] as const
const POSTAL_CODE = /\b\d{6}\b/g
const REQUIRED: Column[] = ['magazin', 'adresa', 'cod postal']
type Column = (typeof COLUMNS)[number]

const LONGEST: Record<Column, number> = {
  magazin: 255,
  adresa: 247,
  'cod postal': 10,
  responsabil: 100,
  email: 255,
  telefon: 30,
}

export const STORE_FILE_MODEL = `\uFEFF${COLUMNS.join(';')}\n`

export async function readStoreFile(
  file: File,
): Promise<{ stores: StoreRow[]; problems: StoreRowProblem[] }> {
  const text = await readText(file)
  const header = text.split(/\r?\n/, 1)[0] ?? ''
  const [first = [], ...others] = readCsv(
    text,
    header.includes(',') && !header.includes(';') ? ',' : ';',
  )
  const columns = readColumns(first)
  const stores: StoreRow[] = []
  const problems: StoreRowProblem[] = []
  const added = new Set<string>()
  const managers = new Map<string, string>()
  for (const [index, values] of others.entries()) {
    if (values.every((value) => value === '')) continue
    const row = index + 2
    const valueOf = (column: Column) => values[columns.indexOf(column)] ?? ''
    const postalCode = readPostalCode(valueOf('cod postal'))
    const store = {
      row,
      name: valueOf('magazin'),
      address: withPostalCode(valueOf('adresa'), postalCode),
      manager: { name: valueOf('responsabil'), email: valueOf('email'), phone: readPhone(valueOf('telefon')) },
    }
    const { name, email, phone } = store.manager
    const hasManager = [name, email, phone].some((value) => value !== '')
    const nameBefore = managers.get(email.toLowerCase()) ?? name
    const tooLong = COLUMNS.find((column) => valueOf(column).length > LONGEST[column])
    if (values.slice(columns.length).some((value) => value !== '')) {
      problems.push({ row, problem: 'Are prea multe coloane.' })
    } else if (!store.name) problems.push({ row, problem: 'Lipsește numele magazinului.' })
    else if (!valueOf('adresa')) problems.push({ row, problem: 'Lipsește adresa.' })
    else if (!postalCode) problems.push({ row, problem: 'Lipsește codul poștal.' })
    else if (!/^\d{6}$/.test(postalCode)) {
      problems.push({ row, problem: 'Codul poștal trebuie să aibă 6 cifre.' })
    } else if (postalCodesIn(valueOf('adresa')).some((code) => code !== postalCode)) {
      problems.push({ row, problem: 'Codul poștal din adresă e altul.' })
    }
    else if (hasManager && !name) problems.push({ row, problem: 'Lipsește numele responsabilului.' })
    else if (hasManager && !email) problems.push({ row, problem: 'Lipsește emailul responsabilului.' })
    else if (tooLong) problems.push({ row, problem: `Prea lung: ${tooLong}.` })
    else if (added.has(storeKey(store))) {
      problems.push({ row, problem: `„${store.name}” apare de două ori la aceeași adresă.` })
    } else if (hasManager && !hasSameName(nameBefore, name)) {
      problems.push({ row, problem: `${email} e deja al lui ${nameBefore}.` })
    } else {
      if (hasManager) managers.set(email.toLowerCase(), nameBefore)
      added.add(storeKey(store))
      stores.push({ ...store, manager: hasManager ? store.manager : null })
    }
  }
  if (stores.length === 0 && problems.length === 0) {
    throw new UserError('Fișierul nu are niciun magazin.')
  }
  return { stores, problems }
}

function readPostalCode(text: string): string {
  const code = text.replace(/\s/g, '')
  return /^\d{5}$/.test(code) ? `0${code}` : code
}

function readPhone(text: string): string {
  return /^\d{9}$/.test(text) ? `0${text}` : text
}

function postalCodesIn(address: string): string[] {
  return address.match(POSTAL_CODE) ?? []
}

function withPostalCode(address: string, postalCode: string): string {
  return address.includes(postalCode) ? address : `${address}, ${postalCode}`
}

export function storeKey({ name, address }: StoreText): string {
  return `${keyWithoutCode({ name, address })}|${postalCodesIn(address).at(-1) ?? ''}`
}

export function isWithoutPostalCode(store: StoreText, row: StoreText): boolean {
  return postalCodesIn(store.address).length === 0 && keyWithoutCode(store) === keyWithoutCode(row)
}

function keyWithoutCode({ name, address }: StoreText): string {
  return `${plain(name)}|${plain(address.replace(POSTAL_CODE, ' '))}`
}

export function hasSameName(one: string, other: string): boolean {
  const wordsOf = (name: string) => plain(name).split(' ').sort().join(' ')
  return wordsOf(one) === wordsOf(other)
}

async function readText(file: File): Promise<string> {
  let content: ArrayBuffer
  try {
    content = await file.arrayBuffer()
  } catch {
    throw new UserError('Fișierul nu poate fi citit. Alege-l din nou.')
  }
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(content)
  } catch {
    throw new UserError('Salvează fișierul ca „CSV UTF-8” și încarcă-l din nou.')
  }
}

function readColumns(header: string[]): Column[] {
  const names = header.map(plain)
  while (names.at(-1) === '') names.pop()
  const columns = names.filter((name): name is Column => COLUMNS.some((column) => column === name))
  const isValid =
    columns.length === names.length &&
    new Set(columns).size === columns.length &&
    REQUIRED.every((column) => columns.includes(column))
  if (!isValid) {
    throw new UserError(`Primul rând trebuie să fie: ${COLUMNS.join(';')}`)
  }
  return columns
}

function readCsv(text: string, delimiter: string): string[][] {
  const rows: string[][] = []
  let values: string[] = []
  let value = ''
  let isQuoted = false
  function endValue() {
    values.push(value.replace(/\s+/g, ' ').trim())
    value = ''
  }
  function endRow() {
    endValue()
    rows.push(values)
    values = []
  }
  for (let i = 0; i < text.length; i++) {
    const letter = text[i]!
    if (isQuoted) {
      if (letter !== '"') value += letter
      else if (text[i + 1] === '"') {
        value += '"'
        i++
      } else isQuoted = false
    } else if (letter === '"' && value.trim() === '') {
      isQuoted = true
      value = ''
    } else if (letter === delimiter) endValue()
    else if (letter === '\n') endRow()
    else value += letter
  }
  if (isQuoted) throw new UserError('O valoare începe cu ghilimele și nu se închide.')
  endRow()
  return rows
}

export function plain(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim()
}
