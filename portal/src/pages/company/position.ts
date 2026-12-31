export interface Position {
  latitude: number
  longitude: number
}

const METERS_PER_DEGREE = 111_195

export function roundPosition({ latitude, longitude }: Position): Position {
  return { latitude: Number(latitude.toFixed(6)), longitude: Number(longitude.toFixed(6)) }
}

export function metersBetween(from: Position, to: Position): number {
  const north = to.latitude - from.latitude
  const east = (to.longitude - from.longitude) * Math.cos((from.latitude * Math.PI) / 180)
  return Math.hypot(north, east) * METERS_PER_DEGREE
}
