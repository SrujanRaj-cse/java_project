import { useState } from 'react'
import { register, saveSession, signIn } from '../api'
import type { AuthResponse } from '../types'

type Props = { onAuthenticated: (session: ReturnType<typeof saveSession>) => void }

export default function AuthScreen({ onAuthenticated }: Props) {
  const [creating, setCreating] = useState(false)
  const [email, setEmail] = useState('')
  const [fullName, setFullName] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: React.FormEvent) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      const response: AuthResponse = creating
        ? await register(email, fullName, password)
        : await signIn(email, password)
      onAuthenticated(saveSession(response))
    } catch (problem) {
      setError(problem instanceof Error ? problem.message : 'Unable to sign in')
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="auth-shell">
      <div className="auth-brand"><span className="brand-mark">N</span><span><b>NORTHSTAR</b><small>TRADE DESK</small></span></div>
      <section className="auth-card">
        <div className="eyebrow">TRADE ORDER MANAGEMENT</div>
        <h1>{creating ? 'Create your account' : 'Welcome back'}</h1>
        <p className="muted">Sign in to view your portfolio and place orders.</p>
        <form onSubmit={submit} className="form-stack">
          {creating && <label>Full name<input autoComplete="name" value={fullName} onChange={e => setFullName(e.target.value)} required maxLength={120} /></label>}
          <label>Email address<input type="email" autoComplete="email" value={email} onChange={e => setEmail(e.target.value)} required /></label>
          <label>Password<input type="password" autoComplete={creating ? 'new-password' : 'current-password'} value={password} onChange={e => setPassword(e.target.value)} minLength={10} required /></label>
          {error && <div className="inline-error" role="alert">{error}</div>}
          <button className="primary-button" disabled={busy}>{busy ? 'Please wait…' : creating ? 'Create account' : 'Sign in'}</button>
        </form>
        <div className="auth-switch">{creating ? 'Already registered?' : 'New to Northstar?'} <button onClick={() => { setCreating(!creating); setError('') }}>{creating ? 'Sign in' : 'Create an account'}</button></div>
      </section>
      <div className="auth-foot">A focused trading workspace for your account.</div>
    </main>
  )
}
