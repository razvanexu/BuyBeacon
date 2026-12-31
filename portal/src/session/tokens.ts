import type { Section } from './sections'

const keyOf = (section: Section) => `session:${section.key}`

export function readToken(section: Section): string | null {
  return sessionStorage.getItem(keyOf(section))
}

export function saveToken(section: Section, token: string) {
  sessionStorage.setItem(keyOf(section), token)
}

export function removeToken(section: Section) {
  sessionStorage.removeItem(keyOf(section))
}
