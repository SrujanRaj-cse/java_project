const MONEY_PATTERN = /^\d+(?:\.\d{0,4})?$/

export function isValidPositiveMoney(value: string): boolean {
  if (!MONEY_PATTERN.test(value)) return false
  const [whole, fraction = ''] = value.split('.')
  return BigInt(whole) * 10_000n + BigInt(fraction.padEnd(4, '0') || '0') > 0n
}

export function isValidPositiveQuantity(value: string): boolean {
  if (!/^\d+$/.test(value)) return false
  const quantity = BigInt(value)
  return quantity > 0n && quantity <= 9_223_372_036_854_775_807n
}

export function multiplyMoneyByQuantity(price: string, quantity: string): string {
  const [whole, fraction = ''] = price.split('.')
  const scaled = BigInt(whole) * 10_000n + BigInt(fraction.padEnd(4, '0') || '0')
  const product = scaled * BigInt(quantity)
  const dollars = product / 10_000n
  const cents = (product % 10_000n).toString().padStart(4, '0')
  return `${dollars}.${cents}`
}

export function formatMoney(value: string | undefined, currency = 'USD', minimumDecimals = 2): string {
  if (!value) return `${currency} 0.00`
  const [rawWhole, rawFraction = ''] = value.split('.')
  const whole = rawWhole.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
  let fraction = rawFraction.replace(/0+$/, '')
  while (fraction.length < minimumDecimals) fraction += '0'
  return `${currency} ${whole}${fraction ? `.${fraction}` : ''}`
}

export function formatQuantity(value: string): string {
  return value.replace(/\B(?=(\d{3})+(?!\d))/g, ',')
}

export function formatCount(value: number): string {
  return new Intl.NumberFormat('en-US', { maximumFractionDigits: 0 }).format(value)
}
