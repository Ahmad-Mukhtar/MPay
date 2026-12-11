import { topUp } from '../api/client'
import type { Cat } from '../api/types'
import { newIdempotencyKey as randomKey } from '../lib/idempotencyKey'
import { formatTreats, MAX_TOP_UP } from '../lib/treats'
import { TreatAmountForm } from './TreatAmountForm'

/** Render with key={cat.id}: switching cats remounts the form, clearing state and keys. */
interface Props {
  cat: Cat
  onSettled: () => void
  add?: typeof topUp
  newIdempotencyKey?: () => string
}

export function AddTreatsForm({ cat, onSettled, add = topUp, newIdempotencyKey = randomKey }: Props) {
  return (
    <TreatAmountForm
      label={`Treats to add to ${cat.name}`}
      verb="Add"
      busyLabel="Adding…"
      max={MAX_TOP_UP}
      perform={(amount, key) => add(cat.id, amount, key)}
      successMessage={(amount) => `Added ${formatTreats(amount)} to ${cat.name}.`}
      onSettled={onSettled}
      newIdempotencyKey={newIdempotencyKey}
    />
  )
}
