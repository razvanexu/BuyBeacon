const PLURALS = new Intl.PluralRules('ro')
const NUMBERS = new Intl.NumberFormat('ro')
const DATES = new Intl.DateTimeFormat('ro', { dateStyle: 'medium', timeStyle: 'short' })

export function countOf(count: number, one: string, many: string): string {
  const plural = PLURALS.select(count)
  if (plural === 'one') return `${count} ${one}`
  return `${NUMBERS.format(count)} ${plural === 'other' ? 'de ' : ''}${many}`
}

export function dateTime(value: string): string {
  return DATES.format(new Date(value))
}
