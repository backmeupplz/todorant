/** A repeated query param (or header) arrives as an array: use its first value */
export function first(value?: string | string[]) {
  return Array.isArray(value) ? value[0] : value
}
