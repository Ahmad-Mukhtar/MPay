import { useId, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'

export interface ActionTab {
  id: string
  label: string
  content: ReactNode
}

/**
 * WAI-ARIA tabs with arrow-key navigation. Every panel stays mounted and inactive ones are only
 * hidden: a form whose last request had an unknown outcome must keep its idempotency key, so
 * switching tabs and back still makes the retry safe.
 */
export function ActionTabs({ label, tabs }: { label: string; tabs: ActionTab[] }) {
  const [activeId, setActiveId] = useState(tabs[0]?.id)
  const tabRefs = useRef(new Map<string, HTMLButtonElement>())
  const baseId = useId()

  function focusTab(index: number) {
    const tab = tabs[(index + tabs.length) % tabs.length]
    if (tab) {
      setActiveId(tab.id)
      tabRefs.current.get(tab.id)?.focus()
    }
  }

  function handleKeyDown(event: KeyboardEvent<HTMLButtonElement>, index: number) {
    const moves: Record<string, number> = { ArrowRight: index + 1, ArrowLeft: index - 1, Home: 0, End: tabs.length - 1 }
    const target = moves[event.key]
    if (target !== undefined) {
      event.preventDefault()
      focusTab(target)
    }
  }

  return (
    <section className="actions" aria-label={label}>
      <div className="tab-list" role="tablist" aria-label={label}>
        {tabs.map((tab, index) => {
          const selected = tab.id === activeId
          return (
            <button
              key={tab.id}
              ref={(element) => {
                if (element) {
                  tabRefs.current.set(tab.id, element)
                } else {
                  tabRefs.current.delete(tab.id)
                }
              }}
              type="button"
              role="tab"
              id={`${baseId}-tab-${tab.id}`}
              aria-selected={selected}
              aria-controls={`${baseId}-panel-${tab.id}`}
              tabIndex={selected ? 0 : -1}
              className="tab"
              onClick={() => setActiveId(tab.id)}
              onKeyDown={(event) => handleKeyDown(event, index)}
            >
              {tab.label}
            </button>
          )
        })}
      </div>
      {tabs.map((tab) => (
        <div
          key={tab.id}
          role="tabpanel"
          id={`${baseId}-panel-${tab.id}`}
          aria-labelledby={`${baseId}-tab-${tab.id}`}
          hidden={tab.id !== activeId}
          className="tab-panel"
        >
          {tab.content}
        </div>
      ))}
    </section>
  )
}
