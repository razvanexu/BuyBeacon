import { expect, test } from 'vitest'
import { readProductFile } from './productFile'

test('a file is read as it is', async () => {
  const text = '\uFEFFnume;stoc\r\nLapte;1\r\n'
  const content = await readProductFile(new File([text], 'produse.csv'))
  const read = new TextDecoder('utf-8', { ignoreBOM: true }).decode(await content.arrayBuffer())
  expect(read).toBe(text)
})

test('a file that is too large is not read', async () => {
  const file = new File(['a'.repeat(1_000_001)], 'produse.csv')
  await expect(readProductFile(file)).rejects.toThrow('Fișierul e prea mare')
})

test('a file changed after it was chosen must be chosen again', async () => {
  const file = new File(['nume'], 'produse.csv')
  file.arrayBuffer = () => Promise.reject(new DOMException('changed', 'NotReadableError'))
  await expect(readProductFile(file)).rejects.toThrow('Alege-l din nou')
})
