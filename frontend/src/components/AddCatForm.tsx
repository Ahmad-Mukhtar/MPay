import { useId, useState, type FormEvent } from "react";
import { createCat } from "../api/client";
import { friendlyMessage } from "../api/errorMessages";
import type { Cat } from "../api/types";

const MAX_NAME_LENGTH = 50;

interface Props {
  /** Called with the new cat so the page can select it. */
  onCreated: (cat: Cat) => void;
  onCancel: () => void;
  create?: typeof createCat;
}

/**
 * Not idempotency-keyed: names are unique, so a retry after a lost response cannot create a
 * second cat; it gets CAT_NAME_TAKEN, and the reloaded list shows the cat was created.
 */
export function AddCatForm({ onCreated, onCancel, create = createCat }: Props) {
  const [name, setName] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const id = useId();

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (saving) {
      return;
    }
    const trimmed = name.trim();
    if (trimmed === "") {
      setError("Give the cat a name.");
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const cat = await create(trimmed);
      setName("");
      onCreated(cat);
    } catch (caught) {
      setError(friendlyMessage(caught));
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <div className="add-cat-preview" aria-hidden="true">
        <div className="tag">
          <span className="tag-hole" />
          <span className="tag-name">{name.trim()}</span>
          <span className="tag-balance">0 treats</span>
        </div>
      </div>
      <form className="add-cat" onSubmit={handleSubmit} noValidate>
        <h2 id={`${id}-title`}>Add a cat</h2>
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
        <p className="muted hint">New cats start with an empty jar.</p>
        <div className="add-cat-actions">
          <button type="button" className="button-quiet" onClick={onCancel}>
            Cancel
          </button>
          <button type="submit" disabled={saving}>
            {saving ? "Adding…" : "Add cat"}
          </button>
        </div>
        <p className="status status-error" role="alert">
          {error ?? ""}
        </p>
      </form>
    </>
  );
}
