import { useMemo, useState } from 'react'
import { isValidPositiveMoney, isValidPositiveQuantity, multiplyMoneyByQuantity, formatMoney } from '../money'
import type { Stock } from '../types'

type Props = {
  stocks: Stock[]
  symbol: string
  lastPrice: string
  availableCash: string
  availableShares: string
  busy: boolean
  onSymbolChange: (symbol: string) => void
  onSubmit: (order: { symbol: string; side: 'BUY' | 'SELL'; price: string; quantity: string }) => Promise<void>
}

export default function OrderTicket({ stocks, symbol, lastPrice, availableCash, availableShares, busy, onSymbolChange, onSubmit }: Props) {
  const [side, setSide] = useState<'BUY' | 'SELL'>('BUY')
  const [price, setPrice] = useState(lastPrice)
  const [quantity, setQuantity] = useState('10')
  const [error, setError] = useState('')
  const selectedStock = stocks.find(stock => stock.symbol === symbol)
  const total = useMemo(() => isValidPositiveMoney(price) && isValidPositiveQuantity(quantity) ? multiplyMoneyByQuantity(price, quantity) : '0.0000', [price, quantity])

  function changeSymbol(value: string) {
    onSymbolChange(value)
    const next = stocks.find(stock => stock.symbol === value)
    if (next) setPrice(next.lastTradedPrice)
  }

  async function submit(event: React.FormEvent) {
    event.preventDefault()
    setError('')
    if (!selectedStock?.active) return setError('This stock is not currently active.')
    if (!isValidPositiveMoney(price)) return setError('Enter a positive limit price with no more than 4 decimal places.')
    if (!isValidPositiveQuantity(quantity)) return setError('Quantity must be a positive whole number.')
    if (side === 'BUY' && compareDecimal(total, availableCash) > 0) return setError('The order value is greater than available cash.')
    if (side === 'SELL' && BigInt(quantity) > BigInt(availableShares || '0')) return setError('Available shares are insufficient for this order.')
    try { await onSubmit({ symbol, side, price, quantity }) } catch (problem) { setError(problem instanceof Error ? problem.message : 'Order could not be placed') }
  }

  return <section className="panel ticket-panel" id="trade">
    <div className="panel-heading"><div><h2>Order ticket</h2><p>Limit order <span className="dot-separator">·</span> Good for day</p></div><span className="ticket-accent">01</span></div>
    <form onSubmit={submit} className="ticket-form">
      <label>SYMBOL<select value={symbol} onChange={event => changeSymbol(event.target.value)}>{stocks.map(stock => <option key={stock.symbol} value={stock.symbol}>{stock.symbol} — {stock.name}</option>)}</select></label>
      <div className="side-switch"><button type="button" className={side === 'BUY' ? 'buy active' : 'buy'} onClick={() => setSide('BUY')}>BUY</button><button type="button" className={side === 'SELL' ? 'sell active' : 'sell'} onClick={() => setSide('SELL')}>SELL</button></div>
      <div className="field-row">
        <label>LIMIT PRICE <span>USD</span><input inputMode="decimal" value={price} onChange={event => setPrice(event.target.value)} placeholder="0.0000" /></label>
        <label>QUANTITY <span>SHARES</span><input inputMode="numeric" value={quantity} onChange={event => setQuantity(event.target.value)} placeholder="0" /></label>
      </div>
      <div className="ticket-meta"><span>Last trade <b>{formatMoney(lastPrice)}</b></span><span>Est. value <b>{formatMoney(total)}</b></span></div>
      <div className="available-line">{side === 'BUY' ? `Available cash · ${formatMoney(availableCash)}` : `Available shares · ${availableShares}`}</div>
      {error && <div className="inline-error" role="alert">{error}</div>}
      <button className={`primary-button order-submit ${side === 'SELL' ? 'sell-button' : ''}`} disabled={busy || stocks.length === 0}>{busy ? 'Submitting…' : `Review ${side.toLowerCase()} order`}</button>
    </form>
  </section>
}

function compareDecimal(left: string, right: string): number {
  const scaled = (value: string) => {
    const [whole, fraction = ''] = value.split('.')
    return BigInt(whole) * 10_000n + BigInt(fraction.padEnd(4, '0') || '0')
  }
  const a = scaled(left); const b = scaled(right)
  return a > b ? 1 : a < b ? -1 : 0
}
