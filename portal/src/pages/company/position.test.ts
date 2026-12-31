import { expect, test } from 'vitest'
import { metersBetween, roundPosition } from './position'

test('a position picked on the map is kept with six decimals', () => {
  expect(roundPosition({ latitude: 44.42681234567, longitude: 26.1 })).toEqual({
    latitude: 44.426812,
    longitude: 26.1,
  })
})

test('the distance between two positions is in meters', () => {
  const from = { latitude: 45, longitude: 21 }

  expect(metersBetween(from, { latitude: 45.001, longitude: 21 })).toBeCloseTo(111.2, 1)
  expect(metersBetween(from, { latitude: 45, longitude: 21.001 })).toBeCloseTo(78.6, 1)
})
