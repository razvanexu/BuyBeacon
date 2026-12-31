import { describe, expect, test } from 'vitest'
import { isWithoutPostalCode, readStoreFile, STORE_FILE_MODEL, storeKey } from './storeFile'

function read(content: string | Uint8Array<ArrayBuffer>) {
  return readStoreFile(new File([content], 'magazine.csv'))
}

describe('a file with stores', () => {
  test('is read with or without managers', async () => {
    const { stores, problems } = await read(
      '\uFEFFMagazin;Adresă;Cod poștal;Responsabil;Email;Telefon;;\r\n' +
        ' Colț ;"Str. Lungă 4; parter,  Arad";310 012;Ana Pop;ana@example.com;0722 000 000;;\r\n' +
        ';;;;;;;\r\n' +
        '"Magazin ""Piață""";Piața Mare 2, 310100 Arad;310100;;;\r\n',
    )

    expect(problems).toEqual([])
    expect(stores).toEqual([
      {
        row: 2,
        name: 'Colț',
        address: 'Str. Lungă 4; parter, Arad, 310012',
        manager: { name: 'Ana Pop', email: 'ana@example.com', phone: '0722 000 000' },
      },
      { row: 4, name: 'Magazin "Piață"', address: 'Piața Mare 2, 310100 Arad', manager: null },
    ])
  })

  test('can be separated by commas, with only the needed columns in any order', async () => {
    const { stores } = await read('cod_postal,adresa,magazin\n310012,"Str. Lungă 4, Arad",Colț')

    expect(stores).toEqual([
      { row: 2, name: 'Colț', address: 'Str. Lungă 4, Arad, 310012', manager: null },
    ])
  })

  test('gets back the zeros that Excel takes from numbers', async () => {
    const { stores } = await read(
      'magazin;adresa;cod postal;responsabil;email;telefon\n' +
        'Colț;Calea Victoriei 49, București;10063;Ana Pop;ana@example.com;722000000',
    )

    expect(stores[0]?.address).toBe('Calea Victoriei 49, București, 010063')
    expect(stores[0]?.manager?.phone).toBe('0722000000')
  })

  test('names every row that has to be corrected', async () => {
    const { problems } = await read(
      [
        'magazin;adresa;cod postal;responsabil;email;telefon',
        ';Str. Lungă 4, Arad;310012',
        'Colț;;310012',
        'Colț;Str. Lungă 4, Arad;310012;;ana@example.com',
        'Colț;Str. Lungă 4, Arad;310012;Ana Pop;;0722',
        'Colț;Str. Lungă 4, Arad;310012;;;;altceva',
        `${'a'.repeat(256)};Str. Lungă 4, Arad;310012`,
        'Colț;Str. Lungă 4, Arad;310012',
        'COLT;str lunga 4 arad;310012',
        'Unu;Str. Lungă 1, Arad;310012;Ana Pop;ana@example.com',
        'Doi;Str. Lungă 2, Arad;310012;POP Ana;Ana@example.com',
        'Trei;Str. Lungă 3, Arad;310012;Dan Ion;ana@example.com',
        'Patru;Str. Lungă 4, Arad',
        'Cinci;Str. Lungă 4, Arad;3100',
        'Colț;Str. Lungă 4, Arad;310099',
        'Șase;Str. Lungă 6, 310011 Arad;310012',
      ].join('\n'),
    )

    expect(problems).toEqual([
      { row: 2, problem: 'Lipsește numele magazinului.' },
      { row: 3, problem: 'Lipsește adresa.' },
      { row: 4, problem: 'Lipsește numele responsabilului.' },
      { row: 5, problem: 'Lipsește emailul responsabilului.' },
      { row: 6, problem: 'Are prea multe coloane.' },
      { row: 7, problem: 'Prea lung: magazin.' },
      { row: 9, problem: '„COLT” apare de două ori la aceeași adresă.' },
      { row: 12, problem: 'ana@example.com e deja al lui Ana Pop.' },
      { row: 13, problem: 'Lipsește codul poștal.' },
      { row: 14, problem: 'Codul poștal trebuie să aibă 6 cifre.' },
      { row: 16, problem: 'Codul poștal din adresă e altul.' },
    ])
  })

  test.each([
    ['', 'Primul rând trebuie să fie'],
    ['magazin;oras\nColț;Arad', 'Primul rând trebuie să fie'],
    ['magazin;adresa\nColț;Arad', 'Primul rând trebuie să fie'],
    ['magazin;adresa;cod postal;adresa\nColț;Arad;310012;Arad', 'Primul rând trebuie să fie'],
    ['magazin;adresa;cod postal\n"Colț;Arad;310012', 'nu se închide'],
    [STORE_FILE_MODEL, 'Fișierul nu are niciun magazin.'],
    [new Uint8Array([0x6d, 0xe3, 0x67]), 'CSV UTF-8'],
  ])('that cannot be used is refused: %j', async (content, message) => {
    await expect(read(content)).rejects.toThrow(message)
  })

  test('has the same store when only the writing differs', () => {
    expect(storeKey({ name: 'Colț', address: 'Str. Lungă 4, Arad' })).toBe(
      storeKey({ name: ' COLT', address: 'str lunga 4  Arad' }),
    )
    expect(storeKey({ name: 'Colț', address: 'Str. Lungă 4, 310012 Arad' })).toBe(
      storeKey({ name: 'Colț', address: 'Str. Lungă 4, Arad, 310012' }),
    )
    expect(storeKey({ name: 'Colț', address: 'Str. Lungă 4, Arad, 310012' })).not.toBe(
      storeKey({ name: 'Colț', address: 'Str. Lungă 4, Arad, 310099' }),
    )
    expect(storeKey({ name: 'Colț', address: 'Str. Lungă 4, Arad' })).not.toBe(
      storeKey({ name: 'Colț', address: 'Str. Lungă 5, Arad' }),
    )
  })

  test.each([
    [' COLT', 'str lunga 4  Arad', true],
    ['Colț', 'Str. Lungă 4, Arad, 310099', false],
    ['Colț', 'Str. Lungă 5, Arad', false],
    ['Piață', 'Str. Lungă 4, Arad', false],
  ])('recognises %j from %j as saved without the code: %j', (name, address, isSaved) => {
    const row = { name: 'Colț', address: 'Str. Lungă 4, 310012 Arad' }

    expect(isWithoutPostalCode({ name, address }, row)).toBe(isSaved)
  })
})
