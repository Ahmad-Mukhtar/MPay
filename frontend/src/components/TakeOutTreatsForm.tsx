import { withdraw } from '../api/client'
import type { Cat } from '../api/types'
import { newIdempotencyKey as randomKey } from '../lib/idempotencyKey'
import { formatTreats } from '../lib/treats'
import { TreatAmountForm } from './TreatAmountForm'

/**
 * Takes treats out of the jar. Like Send, it does not compare the amount with the balance shown:
 * that number can be stale, and the server decides under the cat's row lock.
 * Render with key={cat.id}.
 */
interface Props {
  cat: Cat
  onSettled: () => void
  takeOut?: typeof withdraw
  newIdempotencyKey?: () => string
}

export function TakeOutTreatsForm({ cat, onSettled, takeOut = withdraw, newIdempotencyKey = randomKey }: Props) {
  return (
    <TreatAmountForm
      label={`Treats to take out of ${cat.name}'s jar`}
      verb="Take out"
      busyLabel="Taking out…"
      perform={(amount, key) => takeOut(cat.id, amount, key)}
      successMessage={(amount) => `Took ${formatTreats(amount)} out of ${cat.name}'s jar.`}
      onSettled={onSettled}
      newIdempotencyKey={newIdempotencyKey}
    />
  )
}
