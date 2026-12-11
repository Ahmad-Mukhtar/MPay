import { useEffect, useState } from 'react'
import { getActivity } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { ActivityItem } from '../api/types'
import { formatTreats } from '../lib/treats'

const ACTIVITY_LIMIT = 20
const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

type ActivityState =
  | { kind: 'loading' }
  | { kind: 'loaded'; items: ActivityItem[] }
  | { kind: 'error'; message: string }

interface Props {
  catId: number
  /** Changes whenever the activity may have changed, to trigger a reload. */
  refreshToken: number
}

export function ActivityList({ catId, refreshToken }: Props) {
  const [state, setState] = useState<ActivityState>({ kind: 'loading' })

  useEffect(() => {
    let cancelled = false
    getActivity(catId, ACTIVITY_LIMIT)
      .then((items) => !cancelled && setState({ kind: 'loaded', items }))
      .catch((error: unknown) => !cancelled && setState({ kind: 'error', message: friendlyMessage(error) }))
    return () => {
      cancelled = true
    }
  }, [catId, refreshToken])

  return (
    <section className="history" aria-labelledby="history-heading" aria-busy={state.kind === 'loading'}>
      <h2 id="history-heading">Recent activity</h2>
      {state.kind === 'loading' && <p className="muted">Loading activity…</p>}
      {state.kind === 'error' && <p role="alert" className="status status-error">{state.message}</p>}
      {state.kind === 'loaded' && state.items.length === 0 && (
        <p className="muted">No activity yet. Add treats or send some to get started.</p>
      )}
      {state.kind === 'loaded' && state.items.length > 0 && (
        <ul className="history-list">
          {state.items.map((item) => (
            <ActivityRow key={item.id} item={item} catId={catId} />
          ))}
        </ul>
      )}
    </section>
  )
}

function ActivityRow({ item, catId }: { item: ActivityItem; catId: number }) {
  // Treats leave this cat's jar when it sends a transfer or a withdrawal takes them out.
  const outgoing = item.type === 'WITHDRAWAL' || (item.type === 'TRANSFER' && item.fromCatId === catId)
  const declined = item.status === 'DECLINED'
  const description = describe(item, outgoing)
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

function describe(item: ActivityItem, outgoing: boolean): string {
  switch (item.type) {
    case 'TOP_UP':
      return 'Treats added'
    case 'WITHDRAWAL':
      return 'Treats taken out'
    case 'TRANSFER':
      return outgoing ? `Sent to ${item.toCatName}` : `From ${item.fromCatName}`
  }
}
