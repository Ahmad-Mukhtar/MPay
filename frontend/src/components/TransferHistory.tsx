import { useEffect, useState } from 'react'
import { getHistory } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { TransferHistoryItem } from '../api/types'
import { formatTreats } from '../lib/treats'

const HISTORY_LIMIT = 20
const dateFormat = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

type HistoryState =
  | { kind: 'loading' }
  | { kind: 'loaded'; items: TransferHistoryItem[] }
  | { kind: 'error'; message: string }

interface Props {
  catId: number
  /** Changes whenever the history may have changed, to trigger a reload. */
  refreshToken: number
}

export function TransferHistory({ catId, refreshToken }: Props) {
  const [state, setState] = useState<HistoryState>({ kind: 'loading' })

  useEffect(() => {
    let cancelled = false
    getHistory(catId, HISTORY_LIMIT)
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
        <p className="muted">No treats sent or received yet. Send some to get started.</p>
      )}
      {state.kind === 'loaded' && state.items.length > 0 && (
        <ul className="history-list">
          {state.items.map((item) => (
            <HistoryRow key={item.id} item={item} catId={catId} />
          ))}
        </ul>
      )}
    </section>
  )
}

function HistoryRow({ item, catId }: { item: TransferHistoryItem; catId: number }) {
  const sent = item.fromCatId === catId
  const declined = item.status === 'DECLINED'
  const description = sent ? `Sent to ${item.toCatName}` : `From ${item.fromCatName}`
  const sign = declined ? '' : sent ? '−' : '+'

  return (
    <li className={`history-row${declined ? ' is-declined' : ''}`}>
      <span className="history-what">
        {description}
        {declined && <span className="history-note">Declined: not enough treats</span>}
      </span>
      <span className={`history-amount${sent ? '' : ' is-credit'}`}>
        {sign}
        {formatTreats(item.amount)}
      </span>
      <time className="history-when" dateTime={item.createdAt}>
        {dateFormat.format(new Date(item.createdAt))}
      </time>
    </li>
  )
}
