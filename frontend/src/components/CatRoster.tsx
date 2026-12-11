import type { Cat } from '../api/types'
import { AddCatForm } from './AddCatForm'

interface Props {
  cats: Cat[]
  selectedId: number | undefined
  onSelect: (catId: number) => void
  onCreated: (cat: Cat) => void
}

/** Every cat as a small collar tag; the selected one is filled in brass like the big tag. */
export function CatRoster({ cats, selectedId, onSelect, onCreated }: Props) {
  return (
    <aside className="roster" aria-labelledby="roster-heading">
      <h2 id="roster-heading">Cats</h2>
      {cats.length > 0 && (
        <ul className="roster-list">
          {cats.map((cat) => (
            <li key={cat.id}>
              <button
                type="button"
                className="roster-tag"
                aria-pressed={cat.id === selectedId}
                onClick={() => onSelect(cat.id)}
              >
                <span className="roster-hole" aria-hidden="true" />
                <span className="roster-name">{cat.name}</span>
                <span className="roster-balance">{cat.balance.toLocaleString()}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      <AddCatForm onCreated={onCreated} />
    </aside>
  )
}
