import { Fragment, useCallback, useEffect, useState } from 'react'
import { listCats } from './api/client'
import { friendlyMessage } from './api/errorMessages'
import type { Cat } from './api/types'
import { ActionTabs } from './components/ActionTabs'
import { ActivityList } from './components/ActivityList'
import { AddTreatsForm } from './components/AddTreatsForm'
import { AddCatDialog } from './components/AddCatDialog'
import { CatPicker } from './components/CatPicker'
import { RemoveCatControl } from './components/RemoveCatControl'
import { SendTreatsForm } from './components/SendTreatsForm'
import { TakeOutTreatsForm } from './components/TakeOutTreatsForm'
import { WalletTag } from './components/WalletTag'

type CatsState =
  | { kind: 'loading' }
  | { kind: 'loaded'; cats: Cat[] }
  | { kind: 'error'; message: string }

export default function App() {
  const [catsState, setCatsState] = useState<CatsState>({ kind: 'loading' })
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [refreshToken, setRefreshToken] = useState(0)
  const [addingCat, setAddingCat] = useState(false)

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
      setAddingCat(false)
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
        <p>Every cat has a treat jar. Fill it, empty it, or send treats to a friend.</p>
      </header>
      {renderBody()}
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
    return (
      <main className="workspace">
        <AddCatDialog open={addingCat} onClose={() => setAddingCat(false)} onCreated={handleCreated} />
        {cat ? (
          <section className="cat-bar" aria-label="Choose a cat">
            <CatPicker label="Cat" cats={cats} selectedId={cat.id} onSelect={setSelectedId} />
            <button type="button" className="button-quiet" onClick={() => setAddingCat(true)}>
              Add a cat
            </button>
          </section>
        ) : (
          <div className="empty-cats">
            <p className="muted">No cats yet. Add your first one; it starts with an empty jar.</p>
            <button type="button" onClick={() => setAddingCat(true)}>
              Add a cat
            </button>
          </div>
        )}
        {cat && (
          // One key for everything about the selected cat: switching cats resets the remove
          // confirmation, the tabs (and any pending idempotency key) and the activity paging.
          <Fragment key={cat.id}>
            <section className="cat-header" aria-label={`${cat.name}'s jar`}>
              <WalletTag cat={cat} />
              <RemoveCatControl cat={cat} cats={cats} onRemoved={handleRemoved} onSettled={handleSettled} />
            </section>
            <div className="columns">
              <ActionTabs
                label={`What ${cat.name} can do`}
                tabs={[
                  {
                    id: 'send',
                    label: 'Send',
                    content: <SendTreatsForm sender={cat} cats={cats} onSettled={handleSettled} />,
                  },
                  { id: 'add', label: 'Add treats', content: <AddTreatsForm cat={cat} onSettled={handleSettled} /> },
                  {
                    id: 'take-out',
                    label: 'Take out',
                    content: <TakeOutTreatsForm cat={cat} onSettled={handleSettled} />,
                  },
                ]}
              />
              <ActivityList catId={cat.id} refreshToken={refreshToken} />
            </div>
          </Fragment>
        )}
      </main>
    )
  }
}
