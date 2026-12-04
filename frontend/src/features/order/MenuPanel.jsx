import { useEffect, useRef, useState } from 'react'
import { categoriesOf, itemsUnder, orderApi } from './orderApi.js'
import { formatCents } from '../floor/floorApi.js'

const OPEN_ITEM_REASON = 'Open items (a custom name and price): planned for a future version.'

/**
 * The menu side of the Order screen (wireframes 1.2 to 1.4): search, the
 * top-level menus (Food, Drinks), their groups, a breadcrumb, the item cards,
 * and the add-on panel that opens at the bottom once an item is picked.
 *
 * The tree comes from GET /menu and the live price from
 * GET /menu/items/{id}/price, so this panel calculates no money itself.
 *
 * courses: the open check's courses, for the course picker
 * onAdd:   ({ menuItemId, addOnIds, courseId }) => Promise<boolean>, true once added
 */
export default function MenuPanel({ courses, busy, onAdd, onError }) {
  const [menu, setMenu] = useState(null)
  const [topId, setTopId] = useState(null)
  const [groupId, setGroupId] = useState(null)
  const [query, setQuery] = useState('')
  const [picked, setPicked] = useState(null)

  useEffect(() => {
    let cancelled = false
    orderApi
      .getMenu()
      .then((root) => {
        if (cancelled) return
        setMenu(root)
        const top = categoriesOf(root)[0] ?? null
        setTopId(top?.entryId ?? null)
        setGroupId(categoriesOf(top).find((group) => group.isAvailable)?.entryId ?? null)
      })
      .catch((error) => {
        if (!cancelled) onError(error)
      })
    return () => {
      cancelled = true
    }
  }, [onError])

  if (!menu) {
    return (
      <div className="menu-panel">
        <p className="panel-empty">Loading the menu…</p>
      </div>
    )
  }

  const tops = categoriesOf(menu)
  const top = tops.find((candidate) => candidate.entryId === topId) ?? null
  const groups = categoriesOf(top)
  const group = groups.find((candidate) => candidate.entryId === groupId) ?? null
  const searching = query.trim().length > 0
  const needle = query.trim().toLowerCase()
  const items = searching
    ? itemsUnder(menu).filter((entry) => entry.name.toLowerCase().includes(needle))
    : group
      ? itemsUnder(group)
      : []

  function chooseTop(next) {
    setTopId(next.entryId)
    setGroupId(categoriesOf(next).find((candidate) => candidate.isAvailable)?.entryId ?? null)
    setPicked(null)
  }

  function chooseGroup(next) {
    setGroupId(next.entryId)
    setPicked(null)
  }

  return (
    <div className="menu-panel">
      <div className="menu-search">
        <input
          type="search"
          className="menu-search-input"
          placeholder="Search menu items"
          aria-label="Search menu items"
          value={query}
          onChange={(event) => {
            setQuery(event.target.value)
            setPicked(null)
          }}
        />
        <button type="button" className="button menu-open-item" disabled aria-disabled title={OPEN_ITEM_REASON}>
          Open item
        </button>
      </div>

      {!searching && (
        <>
          <div className="menu-pills" role="group" aria-label="Menus">
            {tops.map((candidate) => (
              <button
                key={candidate.entryId}
                type="button"
                className="segment"
                aria-pressed={candidate.entryId === topId}
                disabled={!candidate.isAvailable}
                onClick={() => chooseTop(candidate)}
              >
                {candidate.name}
              </button>
            ))}
          </div>
          <div className="menu-pills" role="group" aria-label={`${top?.name ?? 'Menu'} groups`}>
            {groups.map((candidate) => (
              <button
                key={candidate.entryId}
                type="button"
                className="segment"
                aria-pressed={candidate.entryId === groupId}
                disabled={!candidate.isAvailable}
                title={candidate.isAvailable ? undefined : 'Not available at this time of day'}
                onClick={() => chooseGroup(candidate)}
              >
                {candidate.name}
              </button>
            ))}
          </div>
        </>
      )}

      <p className="menu-path">
        {searching ? (
          `Search results for “${query.trim()}”`
        ) : (
          <>
            {top?.name}
            {group && <span aria-hidden="true"> › </span>}
            {group?.name}
          </>
        )}
      </p>

      {items.length === 0 ? (
        <p className="panel-empty">{searching ? 'No menu items match.' : 'No items in this group.'}</p>
      ) : (
        <div className="menu-items">
          {items.map((entry) => (
            <button
              key={entry.entryId}
              type="button"
              className="menu-item"
              aria-pressed={picked?.entryId === entry.entryId}
              disabled={!entry.isAvailable || busy}
              onClick={() => setPicked(entry)}
            >
              <span className="menu-item-name">{entry.name}</span>
              <span className="menu-item-price">{entry.isAvailable ? formatCents(entry.priceCents) : 'Sold out'}</span>
            </button>
          ))}
        </div>
      )}

      {picked && (
        <ModifierPanel
          key={picked.entryId}
          item={picked}
          courses={courses}
          busy={busy}
          onError={onError}
          onCancel={() => setPicked(null)}
          onAdd={async (choice) => {
            if (await onAdd(choice)) setPicked(null)
          }}
        />
      )}
    </div>
  )
}

/**
 * Wireframe 1.3: add-ons as toggles with their price, the course picker
 * preselected with the item's default course, and "Price with add-ons" from
 * the price endpoint, refreshed on every toggle.
 */
function ModifierPanel({ item, courses, busy, onAdd, onCancel, onError }) {
  const addOns = item.children.filter((child) => child.type === 'ADD_ON')
  // Items without a default course (drinks) go to course 1, as the API does.
  const [courseId, setCourseId] = useState(item.defaultCourseId ?? courses[0]?.courseId ?? null)
  const [chosen, setChosen] = useState([])
  const [price, setPrice] = useState(null)
  const latest = useRef(0)

  useEffect(() => {
    const request = ++latest.current
    orderApi
      .getPrice(item.entryId, chosen)
      .then((result) => {
        if (request === latest.current) setPrice(result.unitPriceCents)
      })
      .catch((error) => {
        if (request === latest.current) onError(error)
      })
  }, [item.entryId, chosen, onError])

  function toggle(addOnId) {
    // Keep the menu's order, so the request and the check read the same way.
    setChosen((current) =>
      current.includes(addOnId)
        ? current.filter((id) => id !== addOnId)
        : addOns.map((option) => option.entryId).filter((id) => id === addOnId || current.includes(id)),
    )
  }

  return (
    <section className="modifier-panel" aria-label={`${item.name} options`}>
      <header className="modifier-head">
        <h2 className="panel-title">{item.name}</h2>
        <p className="modifier-price">
          <span>{addOns.length > 0 ? 'Price with add-ons' : 'Price'}</span>
          <strong aria-live="polite">{price == null ? '…' : formatCents(price)}</strong>
        </p>
      </header>

      {addOns.length > 0 && (
        <>
          <h3 className="section-label">Add-ons</h3>
          <div className="menu-pills" role="group" aria-label="Add-ons">
            {addOns.map((option) => (
              <button
                key={option.entryId}
                type="button"
                className="segment"
                aria-pressed={chosen.includes(option.entryId)}
                disabled={!option.isAvailable}
                onClick={() => toggle(option.entryId)}
              >
                {option.name}
                {option.priceCents > 0 && <span className="segment-price">+{formatCents(option.priceCents)}</span>}
              </button>
            ))}
          </div>
        </>
      )}

      <h3 className="section-label">Course</h3>
      <div className="menu-pills" role="radiogroup" aria-label="Course">
        {courses.map((course) => (
          <button
            key={course.courseId}
            type="button"
            role="radio"
            className="segment"
            aria-checked={course.courseId === courseId}
            aria-pressed={course.courseId === courseId}
            onClick={() => setCourseId(course.courseId)}
          >
            {course.courseName}
          </button>
        ))}
      </div>

      <div className="modifier-actions">
        <button type="button" className="button" onClick={onCancel}>
          Cancel
        </button>
        <button
          type="button"
          className="button button-primary"
          disabled={busy || courseId == null}
          onClick={() => onAdd({ menuItemId: item.entryId, addOnIds: chosen, courseId })}
        >
          Add to check
        </button>
      </div>
    </section>
  )
}
