import { expect, test } from 'vitest'
import { countOf } from './format'

test.each([
  [0, '0 produse'],
  [1, '1 produs'],
  [2, '2 produse'],
  [19, '19 produse'],
  [20, '20 de produse'],
  [101, '101 produse'],
  [120, '120 de produse'],
  [2000, '2.000 de produse'],
])('%i is written as %s', (count, text) => {
  expect(countOf(count, 'produs', 'produse')).toBe(text)
})
