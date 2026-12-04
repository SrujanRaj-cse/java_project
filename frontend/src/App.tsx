import { useCallback, useEffect, useMemo, useState } from 'react'
import AuthScreen from './components/AuthScreen'
import OrderBookPanel from './components/OrderBookPanel'
import OrderTicket from './components/OrderTicket'
import { api, cancelOrder, clearSession, createAccount, deposit, getBook, getSession, listAccounts, listHoldings, listOrders, listStocks, listTrades, placeOrder, seedHolding } from './api'
import { formatCount, formatMoney, formatQuantity, isValidPositiveMoney, isValidPositiveQuantity } from './money'
import type { Account, Holding, Order, OrderBook, Page, Stock, Trade } from './types'

export default function App() {
  const [session, setSession] = useState(getSession())
  const [accounts, setAccounts] = useState<Account[]>([])
  const [accountId, setAccountId] = useState<number | null>(null)
  const [stocks, setStocks] = useState<Stock[]>([])
  const [symbol, setSymbol] = useState('')
  const [holdings, setHoldings] = useState<Holding[]>([])
  const [orders, setOrders] = useState<Order[]>([])
  const [trades, setTrades] = useState<Trade[]>([])
  const [book, setBook] = useState<OrderBook | null>(null)
  const [loading, setLoading] = useState(false)
  const [placing, setPlacing] = useState(false)
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [showDeposit, setShowDeposit] = useState(false)
  const [depositAmount, setDepositAmount] = useState('')
  const [seedSymbol, setSeedSymbol] = useState('AAPL')
  const [seedQuantity, setSeedQuantity] = useState('25')
  const [seedCost, setSeedCost] = useState('100.0000')
  const [showSeed, setShowSeed] = useState(false)
  const [actionBusy, setActionBusy] = useState(false)

  const activeAccount = accounts.find(account => account.id === accountId) ?? null
  const selectedStock = stocks.find(stock => stock.symbol === symbol) ?? stocks[0]
  const selectedHolding = holdings.find(holding => holding.symbol === symbol)
  const openOrders = useMemo(() => orders.filter(order => order.status === 'NEW' || order.status === 'PARTIALLY_FILLED'), [orders])
  const displayName = session ? `TRADER ${session.userId}` : 'TRADER'

  useEffect(() => {
    if (!session) return
    Promise.all([listStocks(), listAccounts(session.userId)])
      .then(([stockList, accountList]) => {
        setStocks(stockList.filter(stock => stock.active))
        setSymbol(current => current || stockList.find(stock => stock.active)?.symbol || '')
        setAccounts(accountList)
        setAccountId(current => current ?? accountList[0]?.id ?? null)
        setError('')
      })
      .catch(problem => setError(message(problem)))
  }, [session])

  const refreshAccountData = useCallback(async () => {
    if (!accountId) return
    setLoading(true)
    try {
      const [account, holdingList, orderPage, tradePage] = await Promise.all([
        api<Account>(`/accounts/${accountId}`),
        listHoldings(accountId),
        listOrders(accountId),
        listTrades(accountId),
      ])
      setAccounts(current => current.map(item => item.id === account.id ? account : item))
      setHoldings(holdingList)
      setOrders((orderPage as Page<Order>).content)
      setTrades((tradePage as Page<Trade>).content)
      setError('')
    } catch (problem) {
      setError(message(problem))
    } finally {
      setLoading(false)
    }
  }, [accountId])

  const refreshBook = useCallback(async () => {
    if (!symbol) return
    try {
      const result = await getBook(symbol)
      setBook(result.depth)
    } catch (problem) {
      setError(message(problem))
    }
  }, [symbol])

  const refreshAll = useCallback(() => Promise.all([refreshAccountData(), refreshBook()]), [refreshAccountData, refreshBook])

  useEffect(() => {
    if (!session || !accountId) return
    void refreshAll()
    const timer = window.setInterval(() => void refreshAll(), 4000)
    return () => window.clearInterval(timer)
  }, [session, accountId, symbol, refreshAll])

  async function submitOrder(order: { symbol: string; side: 'BUY' | 'SELL'; price: string; quantity: string }) {
    if (!accountId) throw new Error('Select or create an account first.')
    setPlacing(true)
    setError('')
    setNotice('')
    try {
      const placed = await placeOrder(accountId, order)
      setNotice(`${placed.side} ${placed.symbol} order accepted · #${placed.id}`)
      await refreshAll()
    } finally {
      setPlacing(false)
    }
  }

  async function createCashAccount() {
    if (!session) return
    setActionBusy(true)
    try {
      const account = await createAccount(session.userId, 'USD')
      setAccounts(current => [...current, account])
      setAccountId(account.id)
      setNotice('USD cash account created.')
    } catch (problem) { setError(message(problem)) } finally { setActionBusy(false) }
  }

  async function makeDeposit(event: React.FormEvent) {
    event.preventDefault()
    if (!accountId) return
    if (!isValidPositiveMoney(depositAmount)) return setError('Enter a positive deposit with no more than 4 decimal places.')
    setActionBusy(true)
    try {
      await deposit(accountId, depositAmount)
      setDepositAmount('')
      setShowDeposit(false)
      setNotice('Cash deposit completed.')
      await refreshAccountData()
    } catch (problem) { setError(message(problem)) } finally { setActionBusy(false) }
  }

  async function makeSeed(event: React.FormEvent) {
    event.preventDefault()
    if (!accountId) return
    if (!isValidPositiveQuantity(seedQuantity)) return setError('Share quantity must be a positive whole number.')
    if (!isValidPositiveMoney(seedCost)) return setError('Average cost must be positive with no more than 4 decimal places.')
    setActionBusy(true)
    try {
      await seedHolding(accountId, { symbol: seedSymbol, quantity: seedQuantity, averageCost: seedCost })
      setShowSeed(false)
      setNotice(`${seedQuantity} ${seedSymbol} demo shares added to the account.`)
      await refreshAccountData()
    } catch (problem) { setError(message(problem)) } finally { setActionBusy(false) }
  }

  async function removeOrder(order: Order) {
    try {
      await cancelOrder(order.id)
      setNotice(`Order #${order.id} cancelled.`)
      await refreshAll()
    } catch (problem) { setError(message(problem)) }
  }

  function signOut() {
    clearSession()
    setSession(null)
    setAccounts([])
    setAccountId(null)
  }

  if (!session) return <AuthScreen onAuthenticated={setSession} />

  return <div className="app-shell">
    <aside className="sidebar">
      <a className="brand" href="#top"><span className="brand-mark">N</span><span><b>NORTHSTAR</b><small>TRADE DESK</small></span></a>
      <nav className="primary-nav" aria-label="Main navigation">
        <a className="nav-item active" href="#top"><span>▦</span> Overview</a>
        <a className="nav-item" href="#trade"><span>⇄</span> Trade</a>
        <a className="nav-item" href="#orders"><span>▤</span> Orders</a>
        <a className="nav-item" href="#portfolio"><span>◫</span> Portfolio</a>
        <a className="nav-item" href="#activity"><span>◷</span> Activity</a>
      </nav>
      <div className="nav-section-label">MARKETS</div>
      <div className="market-nav"><span className="status-dot" /> US Equities</div>
      <div className="market-nav"><span className="status-dot" /> India Equities</div>
      <div className="sidebar-bottom"><div className="eyebrow">ACCOUNT</div><b>{displayName}</b><button className="text-button" onClick={signOut}>Sign out</button></div>
    </aside>

    <main className="workspace" id="top">
      <header className="topbar">
        <div className="breadcrumb">Markets <span>/</span> Overview</div>
        <div className="topbar-right">
          <label className="account-select"><span>Account</span><select value={accountId ?? ''} onChange={event => setAccountId(Number(event.target.value) || null)} disabled={!accounts.length}>{accounts.map(account => <option key={account.id} value={account.id}>Account #{account.id} · {account.currency}</option>)}</select></label>
          <div className="avatar">{session.userId.toString().slice(-2)}</div>
        </div>
      </header>

      <div className="page-content">
        <div className="page-title-row">
          <div><div className="eyebrow">MARKET SESSION OPEN</div><h1>Trading overview</h1><p className="muted">Account balances, orders and positions at a glance.</p></div>
          <div className="title-actions"><span className="live-pill"><i /> LIVE MARKETS</span><button className="secondary-button" onClick={() => setShowDeposit(true)} disabled={!activeAccount}>＋ Deposit</button></div>
        </div>

        {error && <div className="notice error-notice" role="alert"><span>{error}</span><button onClick={() => setError('')}>Dismiss</button></div>}
        {notice && <div className="notice success-notice" role="status"><span>{notice}</span><button onClick={() => setNotice('')}>Dismiss</button></div>}

        {accounts.length === 0 ? <section className="empty-account panel"><div className="empty-icon">＋</div><h2>Set up your trading account</h2><p>Create a USD account, then deposit cash or seed demo shares to try the order flow.</p><button className="primary-button" disabled={actionBusy} onClick={() => void createCashAccount()}>{actionBusy ? 'Creating…' : 'Create USD account'}</button></section> : <>
          <section className="summary-grid">
            <Summary label="CASH BALANCE" value={formatMoney(activeAccount?.balance, activeAccount?.currency)} note="Total account cash" />
            <Summary label="AVAILABLE CASH" value={formatMoney(activeAccount?.available, activeAccount?.currency)} note="Ready for new BUY orders" tone="green" />
            <Summary label="RESERVED CASH" value={formatMoney(activeAccount?.reserved, activeAccount?.currency)} note={`${openOrders.filter(order => order.side === 'BUY').length} open BUY orders`} tone="amber" />
            <Summary label="OPEN POSITIONS" value={formatCount(holdings.filter(holding => BigInt(holding.quantity) > 0n).length)} note={`${formatQuantity(holdings.reduce((sum, holding) => sum + BigInt(holding.quantity), 0n).toString())} shares held`} />
          </section>

          <section className="trading-grid">
            <section className="panel watch-panel">
              <div className="panel-heading"><div><h2>Market watch</h2><p>Active instruments</p></div><span className="muted small-copy">{stocks.length} symbols</span></div>
              <div className="watch-labels"><span>SYMBOL</span><span>LAST PRICE</span><span>EXCHANGE</span></div>
              <div className="watch-list">{stocks.map(stock => <button key={stock.symbol} className={`watch-row ${stock.symbol === symbol ? 'selected' : ''}`} onClick={() => setSymbol(stock.symbol)}><b>{stock.symbol}</b><span>{formatMoney(stock.lastTradedPrice)}</span><small>{stock.exchange}</small></button>)}</div>
            </section>
            <OrderBookPanel symbol={symbol} book={book} lastPrice={selectedStock?.lastTradedPrice} />
            {activeAccount && <OrderTicket stocks={stocks} symbol={symbol} lastPrice={selectedStock?.lastTradedPrice ?? '0'} availableCash={activeAccount.available} availableShares={selectedHolding?.availableQuantity ?? '0'} busy={placing} onSymbolChange={setSymbol} onSubmit={submitOrder} />}
          </section>

          <section className="lower-grid">
            <section className="panel table-panel" id="orders">
              <div className="panel-heading"><div><h2>Open orders</h2><p>{openOrders.length} working orders</p></div><span className="refresh-note">{loading ? 'Updating…' : 'Auto refresh · 4s'}</span></div>
              <div className="table-scroll"><table><thead><tr><th>SYMBOL</th><th>SIDE</th><th>QTY</th><th>FILLED</th><th>LIMIT</th><th>STATUS</th><th /></tr></thead><tbody>
                {openOrders.map(order => <tr key={order.id}><td><b>{order.symbol}</b><small>#{order.id}</small></td><td><span className={`side-tag ${order.side.toLowerCase()}`}>{order.side}</span></td><td>{formatQuantity(order.quantity)}</td><td>{formatQuantity(order.filledQuantity)}</td><td>{formatMoney(order.price)}</td><td><span className="status-tag">{order.status === 'PARTIALLY_FILLED' ? 'PARTIAL' : 'OPEN'}</span></td><td><button className="cancel-button" onClick={() => void removeOrder(order)}>Cancel</button></td></tr>)}
                {!openOrders.length && <tr><td colSpan={7} className="empty-cell">No open orders. Place a limit order to get started.</td></tr>}
              </tbody></table></div>
            </section>

            <section className="panel table-panel" id="portfolio">
              <div className="panel-heading"><div><h2>Portfolio</h2><p>{holdings.length} stock positions</p></div><button className="text-button" onClick={() => setShowSeed(true)}>＋ Seed demo shares</button></div>
              <div className="table-scroll"><table><thead><tr><th>SYMBOL</th><th>SHARES</th><th>AVAILABLE</th><th>AVG COST</th></tr></thead><tbody>
                {holdings.map(holding => <tr key={holding.symbol}><td><b>{holding.symbol}</b></td><td>{formatQuantity(holding.quantity)}</td><td>{formatQuantity(holding.availableQuantity)}</td><td>{formatMoney(holding.averageCost)}</td></tr>)}
                {!holdings.length && <tr><td colSpan={4} className="empty-cell">No holdings yet. Seed demo shares to try a SELL order.</td></tr>}
              </tbody></table></div>
            </section>
          </section>

          <section className="panel table-panel activity-panel" id="activity">
            <div className="panel-heading"><div><h2>Recent trades</h2><p>Executed activity for this account</p></div><span className="muted small-copy">Latest {trades.length}</span></div>
            <div className="table-scroll"><table><thead><tr><th>TIME</th><th>SYMBOL</th><th>TRADE</th><th>QUANTITY</th><th>PRICE</th><th>ORDER IDs</th></tr></thead><tbody>
              {trades.map(trade => <tr key={trade.id}><td>{new Date(trade.executedAt).toLocaleString()}</td><td><b>{trade.symbol}</b></td><td><span className="status-tag executed">EXECUTED</span></td><td>{formatQuantity(trade.quantity)}</td><td>{formatMoney(trade.price)}</td><td className="muted">#{trade.buyOrderId} / #{trade.sellOrderId}</td></tr>)}
              {!trades.length && <tr><td colSpan={6} className="empty-cell">No trades executed yet.</td></tr>}
            </tbody></table></div>
          </section>
        </>}
      </div>
    </main>

    {showDeposit && <Modal title="Deposit cash" onClose={() => setShowDeposit(false)}><p className="muted">Add cash to account #{accountId}.</p><form className="modal-form" onSubmit={makeDeposit}><label>AMOUNT <span>{activeAccount?.currency}</span><input autoFocus inputMode="decimal" placeholder="1000.0000" value={depositAmount} onChange={event => setDepositAmount(event.target.value)} /></label><div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setShowDeposit(false)}>Cancel</button><button className="primary-button" disabled={actionBusy}>{actionBusy ? 'Depositing…' : 'Deposit'}</button></div></form></Modal>}
    {showSeed && <Modal title="Seed demo shares" onClose={() => setShowSeed(false)}><p className="muted">Development only. Creates a holding if one does not already exist.</p><form className="modal-form" onSubmit={makeSeed}><label>SYMBOL<select value={seedSymbol} onChange={event => setSeedSymbol(event.target.value)}>{stocks.map(stock => <option key={stock.symbol} value={stock.symbol}>{stock.symbol} — {stock.name}</option>)}</select></label><div className="field-row"><label>SHARES<input inputMode="numeric" value={seedQuantity} onChange={event => setSeedQuantity(event.target.value)} /></label><label>AVERAGE COST<input inputMode="decimal" value={seedCost} onChange={event => setSeedCost(event.target.value)} /></label></div><div className="modal-actions"><button type="button" className="secondary-button" onClick={() => setShowSeed(false)}>Cancel</button><button className="primary-button" disabled={actionBusy}>{actionBusy ? 'Seeding…' : 'Add demo shares'}</button></div></form></Modal>}
  </div>
}

function Summary({ label, value, note, tone = '' }: { label: string; value: string; note: string; tone?: string }) {
  return <article className="summary-card"><div className="summary-label">{label}</div><strong className={tone}>{value}</strong><small>{note}</small></article>
}

function Modal({ title, children, onClose }: { title: string; children: React.ReactNode; onClose: () => void }) {
  return <div className="modal-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget) onClose() }}><section className="modal" role="dialog" aria-modal="true" aria-label={title}><div className="modal-heading"><h2>{title}</h2><button className="close-button" onClick={onClose} aria-label="Close">×</button></div>{children}</section></div>
}

function message(problem: unknown): string {
  return problem instanceof Error ? problem.message : 'Something went wrong. Please try again.'
}
