import { useCallback, useEffect, useState } from 'react'
import { listCats } from './api/client'
import { friendlyMessage } from './api/errorMessages'
import type { Cat } from './api/types'
import { SendTreatsForm } from './components/SendTreatsForm'
import { TransferHistory } from './components/TransferHistory'
import { WalletTag } from './components/WalletTag'

type CatsState =
  | { kind: 'loading' }
  | { kind: 'loaded'; cats: Cat[] }
  | { kind: 'error'; message: string }

export default function App() {
  const [catsState, setCatsState] = useState<CatsState>({ kind: 'loading' })
  const [senderId, setSenderId] = useState<number | null>(null)
  const [refreshToken, setRefreshToken] = useState(0)

  const loadCats = useCallback(() => {
    listCats()
      .then((cats) => {
        setCatsState({ kind: 'loaded', cats })
        setSenderId((current) => current ?? cats[0]?.id ?? null)
      })
      .catch((error: unknown) => setCatsState({ kind: 'error', message: friendlyMessage(error) }))
  }, [])

  useEffect(loadCats, [loadCats])

  const handleSettled = useCallback(() => {
    loadCats()
    setRefreshToken((token) => token + 1)
  }, [loadCats])

  return (
    <div className="page">
      <header className="masthead">
        <h1>MeowPay</h1>
        <p>Send treats from one cat to another.</p>
      </header>
      <main>{renderBody()}</main>
    </div>
  )

  function renderBody() {
    if (catsState.kind === 'loading') {
      return <p className="muted">Loading cats…</p>
    }
    if (catsState.kind === 'error') {
      return (
        <div className="load-error" role="alert">
          <p>{catsState.message}</p>
          <button type="button" onClick={loadCats}>
            Try again
          </button>
        </div>
      )
    }
    const sender = catsState.cats.find((cat) => cat.id === senderId)
    if (!sender) {
      return <p className="muted">No cats yet.</p>
    }
    return (
      <>
        <section className="wallet" aria-label="Sending cat">
          <div className="sender-picker">
            <label htmlFor="sender">Sending as</label>
            <select id="sender" value={sender.id} onChange={(e) => setSenderId(Number(e.target.value))}>
              {catsState.cats.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>
          </div>
          <WalletTag cat={sender} />
        </section>
        <div className="columns">
          <SendTreatsForm key={sender.id} sender={sender} cats={catsState.cats} onSettled={handleSettled} />
          <TransferHistory catId={sender.id} refreshToken={refreshToken} />
        </div>
      </>
    )
  }
}
