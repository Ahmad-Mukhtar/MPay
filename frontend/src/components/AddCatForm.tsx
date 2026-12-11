import { useId, useState, type FormEvent } from 'react'
import { createCat } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'

const MAX_NAME_LENGTH = 50

interface Props {
  /** Called with the new cat so the page can select it. */
  onCreated: (cat: Cat) => void
  create?: typeof createCat
}

/**
 * Not idempotency-keyed: names are unique, so a retry after a lost response cannot create a
 * second cat; it gets CAT_NAME_TAKEN, and the reloaded list shows the cat was created.
 */
export function AddCatForm({ onCreated, create = createCat }: Props) {
  const [name, setName] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const id = useId()

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (saving) {
      return
    }
    const trimmed = name.trim()
    if (trimmed === '') {
      setError('Give the cat a name.')
      return
    }
    setSaving(true)
    setError(null)
    try {
      const cat = await create(trimmed)
      setName('')
      onCreated(cat)
    } catch (caught) {
      setError(friendlyMessage(caught))
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="panel add-cat-form" onSubmit={handleSubmit} noValidate>
      <h2>Add a cat</h2>
      <p className="muted hint">New cats start with 0 treats.</p>
      <fieldset disabled={saving}>
        <label htmlFor={id}>Name</label>
        <input
          id={id}
          type="text"
          autoComplete="off"
          maxLength={MAX_NAME_LENGTH}
          value={name}
          onChange={(e) => setName(e.target.value)}
        />
      </fieldset>
      <button type="submit" className="button-quiet" disabled={saving}>
        {saving ? 'Adding…' : 'Add cat'}
      </button>
      <p className="status status-error" role="alert">
        {error ?? ''}
      </p>
    </form>
  )
}
