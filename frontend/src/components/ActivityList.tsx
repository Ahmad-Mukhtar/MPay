import { useEffect, useState } from 'react'
import { getActivity } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { ActivityItem } from '../api/types'
import { formatTreats } from '../lib/treats'

const PAGE_SIZE = 20
// The API's own cap on one activity request.
const MAX_ITEMS = 100
const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

type ActivityState =
  | { kind: 'loading' }
  | { kind: 'loaded'; items: ActivityItem[]; limit: number }
  | { kind: 'error'; message: string }

interface Props {
  catId: number
  /** Changes whenever the activity may have changed, to trigger a reload. */
  refreshToken: number
}

/**
 * The newest entries, in a list that scrolls inside the panel (about seven rows tall) so a busy
 * cat never makes the page long. "Show older" asks for the next 20, up to the API's cap.
 */

export function ActivityList({ catId, refreshToken }: Props) {
  const [state, setState] = useState<ActivityState>({ kind: 'loading' })
  const [limit, setLimit] = useState(PAGE_SIZE)

  useEffect(() => {
    let cancelled = false
    getActivity(catId, limit)
      .then((items) => !cancelled && setState({ kind: 'loaded', items, limit }))
      .catch((error: unknown) => !cancelled && setState({ kind: 'error', message: friendlyMessage(error) }))
    return () => {
      cancelled = true
    }
  }, [catId, refreshToken, limit])

  // A full page means there may be older entries; a short one means this is all of them.
  const mayHaveOlder = state.kind === 'loaded' && state.items.length === state.limit && limit < MAX_ITEMS
  const loadingOlder = state.kind === 'loaded' && state.limit !== limit

  return (
    <section className="history" aria-labelledby="history-heading" aria-busy={state.kind === 'loading'}>
      <h2 id="history-heading">Recent activity</h2>
      {state.kind === 'loading' && <p className="muted">Loading activity…</p>}
      {state.kind === 'error' && <p role="alert" className="status status-error">{state.message}</p>}
      {state.kind === 'loaded' && state.items.length === 0 && (
        <p className="muted">No activity yet. Add treats or send some to get started.</p>
      )}
      {state.kind === 'loaded' && state.items.length > 0 && (
        // Focusable so keyboard users can scroll the list on its own.
        <div className="history-scroll" role="region" aria-label="Activity entries" tabIndex={0}>
          <ul className="history-list">
            {state.items.map((item) => (
              <ActivityRow key={item.id} item={item} catId={catId} />
            ))}
          </ul>
          {(mayHaveOlder || loadingOlder) && (
            <button
              type="button"
              className="button-quiet history-more"
              disabled={loadingOlder}
              onClick={() => setLimit((current) => Math.min(current + PAGE_SIZE, MAX_ITEMS))}
            >
              {loadingOlder ? 'Loading…' : 'Show older activity'}
            </button>
          )}
        </div>
      )}
    </section>
  )
}

function ActivityRow({ item, catId }: { item: ActivityItem; catId: number }) {
  // Treats leave this cat's jar when it sends a transfer or a withdrawal takes them out.
  const outgoing = item.type === 'WITHDRAWAL' || (item.type === 'TRANSFER' && item.fromCatId === catId)
  const declined = item.status === 'DECLINED'
  const description = describe(item)
  const sign = declined ? '' : outgoing ? '−' : '+'

  return (
    <li className={`history-row${declined ? ' is-declined' : ''}`}>
      <span className="history-what">
        {description}
        {declined && <span className="history-note">Declined: not enough treats</span>}
      </span>
      <span className={`history-amount${item.type === 'WITHDRAWAL' ? ' is-withdrawal' : outgoing ? '' : ' is-credit'}`}>
        {sign}
        {formatTreats(item.amount)}
      </span>
      <time className="history-when" dateTime={item.createdAt}>
        {dateFormat.format(new Date(item.createdAt))}
      </time>
    </li>
  )
}

function describe(item: ActivityItem): string {
  switch (item.type) {
    case 'TOP_UP':
      return `Added to ${item.toCatName}'s jar`
    case 'WITHDRAWAL':
      return `Taken out of ${item.fromCatName}'s jar`
    case 'TRANSFER':
      return `Sent from ${item.fromCatName} to ${item.toCatName}`
  }
}
