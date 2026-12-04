import type { OrderBook, PriceLevel } from '../types'
import { formatMoney, formatQuantity } from '../money'

type Props = { symbol: string; book: OrderBook | null; lastPrice?: string }

function Levels({ levels, side }: { levels: PriceLevel[]; side: 'ask' | 'bid' }) {
  return <>
    {levels.slice(0, 5).map((level, index) => (
      <div className={`book-row ${side}`} key={`${level.price}-${index}`}>
        <span>{formatMoney(level.price)}</span><span>{formatQuantity(level.quantity)}</span><small>{level.orderCount} orders</small>
      </div>
    ))}
    {levels.length === 0 && <div className="empty-inline">No resting orders</div>}
  </>
}

export default function OrderBookPanel({ symbol, book, lastPrice }: Props) {
  const bestAsk = book?.asks[0]?.price
  const bestBid = book?.bids[0]?.price
  return <section className="panel book-panel">
    <div className="panel-heading"><div><h2>Order book</h2><p>{symbol} <span className="dot-separator">·</span> Depth 5</p></div><span className="live-indicator">LIVE</span></div>
    <div className="book-labels"><span>PRICE</span><span>SIZE</span><span>ORDERS</span></div>
    <div className="book-side asks"><Levels levels={[...(book?.asks ?? [])].reverse()} side="ask" /></div>
    <div className="spread-line"><span>LAST TRADE</span><b>{lastPrice ? formatMoney(lastPrice) : '—'}</b><span>SPREAD</span><b>{bestAsk && bestBid ? formatMoney(subtractDecimal(bestAsk, bestBid)) : '—'}</b></div>
    <div className="book-side bids"><Levels levels={book?.bids ?? []} side="bid" /></div>
  </section>
}

function subtractDecimal(left: string, right: string): string {
  const toScaled = (value: string) => {
    const [whole, fraction = ''] = value.split('.')
    return BigInt(whole) * 10_000n + BigInt(fraction.padEnd(4, '0') || '0')
  }
  const difference = toScaled(left) - toScaled(right)
  return `${difference / 10_000n}.${(difference % 10_000n).toString().padStart(4, '0')}`
}
