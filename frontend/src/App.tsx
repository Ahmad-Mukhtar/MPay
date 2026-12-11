import { useCallback, useEffect, useState } from 'react'
import { listCats } from './api/client'
import { friendlyMessage } from './api/errorMessages'
import type { Cat } from './api/types'
import { ActivityList } from './components/ActivityList'
import { AddCatForm } from './components/AddCatForm'
import { AddTreatsForm } from './components/AddTreatsForm'
import { RemoveCatControl } from './components/RemoveCatControl'
import { SendTreatsForm } from './components/SendTreatsForm'
import { WalletTag } from './components/WalletTag'

type CatsState =
  | { kind: 'loading' }
  | { kind: 'loaded'; cats: Cat[] }
  | { kind: 'error'; message: string }

export default function App() {
  const [catsState, setCatsState] = useState<CatsState>({ kind: 'loading' })
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [refreshToken, setRefreshToken] = useState(0)

  const loadCats = useCallback(() => {
    listCats()
      .then((cats) => setCatsState({ kind: 'loaded', cats }))
      .catch((error: unknown) => setCatsState({ kind: 'error', message: friendlyMessage(error) }))
  }, [])

  useEffect(loadCats, [loadCats])

  const handleSettled = useCallback(() => {
    loadCats()
    setRefreshToken((token) => token + 1)
  }, [loadCats])

  const handleCreated = useCallback(
    (cat: Cat) => {
      setSelectedId(cat.id)
      loadCats()
    },
    [loadCats],
  )

  const handleRemoved = useCallback(() => {
    setSelectedId(null)
    loadCats()
  }, [loadCats])

  return (
    <div className="page">
      <header className="masthead">
        <h1>MeowPay</h1>
        <p>Add cats, fill their treat jars, and send treats between them.</p>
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
    const { cats } = catsState
    // Falls back to the first cat when nothing is selected or the selected cat was removed.
    const cat = cats.find((candidate) => candidate.id === selectedId) ?? cats[0]
    if (!cat) {
      return (
        <div className="empty-state">
          <p>There are no cats yet. Add the first one to get started.</p>
          <AddCatForm onCreated={handleCreated} />
        </div>
      )
    }
    return (
      <>
        <section className="wallet" aria-label="Selected cat">
          <div className="sender-picker">
            <label htmlFor="sender">Cat</label>
            <select id="sender" value={cat.id} onChange={(e) => setSelectedId(Number(e.target.value))}>
              {cats.map((candidate) => (
                <option key={candidate.id} value={candidate.id}>
                  {candidate.name}
                </option>
              ))}
            </select>
          </div>
          <WalletTag cat={cat} />
          <RemoveCatControl key={cat.id} cat={cat} onRemoved={handleRemoved} />
        </section>
        <div className="columns">
          <div className="stack">
            <SendTreatsForm key={`send-${cat.id}`} sender={cat} cats={cats} onSettled={handleSettled} />
            <AddTreatsForm key={`add-${cat.id}`} cat={cat} onSettled={handleSettled} />
            <AddCatForm onCreated={handleCreated} />
          </div>
          <ActivityList catId={cat.id} refreshToken={refreshToken} />
        </div>
      </>
    )
  }
}
