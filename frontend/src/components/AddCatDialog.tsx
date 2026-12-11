import { useEffect, useRef } from 'react'
import type { Cat } from '../api/types'
import { AddCatForm } from './AddCatForm'

interface Props {
  open: boolean
  onClose: () => void
  onCreated: (cat: Cat) => void
}

/**
 * Native modal dialog: the browser traps focus, blocks the page behind it and closes on Escape.
 * The form is mounted only while open, so each opening starts with an empty name.
 */
export function AddCatDialog({ open, onClose, onCreated }: Props) {
  const ref = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    const dialog = ref.current
    if (open && dialog && !dialog.open) {
      dialog.showModal()
    } else if (!open && dialog?.open) {
      dialog.close()
    }
  }, [open])

  return (
    <dialog ref={ref} className="add-cat-dialog" aria-label="Add a cat" onClose={onClose}>
      {open && <AddCatForm onCreated={onCreated} onCancel={onClose} />}
    </dialog>
  )
}
