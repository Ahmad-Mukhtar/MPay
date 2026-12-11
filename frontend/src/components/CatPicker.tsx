import { useCallback, useId, useState, type KeyboardEvent } from 'react'
import type { Cat } from '../api/types'

interface Props {
  label: string
  cats: Cat[]
  selectedId: number | null
  onSelect: (catId: number) => void
  placeholder?: string
}

/**
 * Searchable dropdown for picking a cat (WAI-ARIA combobox with a listbox popup). With many cats
 * a plain list or a native select means scrolling; here typing "lu" narrows the list, and the
 * list itself scrolls inside a fixed height so the page never grows.
 */
export function CatPicker({ label, cats, selectedId, onSelect, placeholder = 'Choose a cat' }: Props) {
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [activeIndex, setActiveIndex] = useState(0)
  const id = useId()
  const listId = `${id}-list`

  const selected = cats.find((cat) => cat.id === selectedId)
  const needle = query.trim().toLocaleLowerCase()
  const matches = needle === '' ? cats : cats.filter((cat) => cat.name.toLocaleLowerCase().includes(needle))
  const active = open ? matches[activeIndex] : undefined
  const optionId = (catId: number) => `${id}-option-${catId}`

  // Stable callback ref: runs once when the list opens, so the current cat is in view without
  // fighting the user's own scrolling afterwards. (scrollIntoView is missing in some test DOMs.)
  const revealSelected = useCallback((list: HTMLUListElement | null) => {
    list?.querySelector('[aria-selected="true"]')?.scrollIntoView?.({ block: 'nearest' })
  }, [])

  function openList() {
    setQuery('')
    setActiveIndex(Math.max(0, cats.findIndex((cat) => cat.id === selectedId)))
    setOpen(true)
  }

  function close() {
    setOpen(false)
    setQuery('')
  }

  function choose(cat: Cat) {
    onSelect(cat.id)
    close()
  }

  function moveTo(index: number) {
    const next = Math.min(Math.max(index, 0), matches.length - 1)
    setActiveIndex(next)
    const cat = matches[next]
    if (cat) {
      document.getElementById(optionId(cat.id))?.scrollIntoView?.({ block: 'nearest' })
    }
  }

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    switch (event.key) {
      case 'ArrowDown':
        event.preventDefault()
        if (open) {
          moveTo(activeIndex + 1)
        } else {
          openList()
        }
        break
      case 'ArrowUp':
        event.preventDefault()
        if (open) {
          moveTo(activeIndex - 1)
        }
        break
      case 'Enter':
        // Picking from the open list must not also submit the surrounding form.
        if (open) {
          event.preventDefault()
          if (active) {
            choose(active)
          }
        }
        break
      case 'Escape':
        if (open) {
          event.preventDefault()
          close()
        }
        break
      default: {
        // Typing into the closed field starts a fresh search. React applies this state before
        // the browser inserts the character, so the keystroke lands in an empty field instead
        // of being appended to the selected cat's name.
        const startsSearch = event.key.length === 1 || event.key === 'Backspace' || event.key === 'Delete'
        if (!open && startsSearch && !event.ctrlKey && !event.metaKey && !event.altKey) {
          openList()
        }
      }
    }
  }

  return (
    <div className="picker">
      <label htmlFor={id}>{label}</label>
      <div className="picker-field">
        <input
          id={id}
          type="text"
          role="combobox"
          autoComplete="off"
          aria-expanded={open}
          aria-controls={listId}
          aria-autocomplete="list"
          aria-activedescendant={active ? optionId(active.id) : undefined}
          placeholder={open && selected ? selected.name : placeholder}
          value={open ? query : (selected?.name ?? '')}
          onClick={() => !open && openList()}
          onBlur={close}
          onKeyDown={handleKeyDown}
          onChange={(e) => {
            setQuery(e.target.value)
            setActiveIndex(0)
            setOpen(true)
          }}
        />
        <span className="picker-chevron" aria-hidden="true" />
      </div>
      {open && (
        <ul className="picker-list" role="listbox" id={listId} aria-label={label} ref={revealSelected}>
          {matches.length === 0 && <li className="picker-empty">No cat named “{query.trim()}”</li>}
          {matches.map((cat, index) => (
            <li
              key={cat.id}
              id={optionId(cat.id)}
              role="option"
              aria-selected={cat.id === selectedId}
              className={`picker-option${index === activeIndex ? ' is-active' : ''}`}
              // mousedown would blur the input (closing the list) before the click lands.
              onMouseDown={(e) => e.preventDefault()}
              onClick={() => choose(cat)}
              onMouseEnter={() => setActiveIndex(index)}
            >
              <span className="picker-name">{cat.name}</span>
              <span className="picker-balance">{cat.balance.toLocaleString()} treats</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
