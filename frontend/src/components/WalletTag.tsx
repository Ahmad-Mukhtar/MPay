import type { Cat } from '../api/types'
import { formatTreats } from '../lib/treats'

/** The selected cat's balance, drawn as a collar ID tag. */
export function WalletTag({ cat }: { cat: Cat }) {
  return (
    <div className="tag" aria-live="polite">
      <span className="tag-hole" aria-hidden="true" />
      <span className="tag-name">{cat.name}</span>
      <span className="tag-balance">{formatTreats(cat.balance)}</span>
    </div>
  )
}
