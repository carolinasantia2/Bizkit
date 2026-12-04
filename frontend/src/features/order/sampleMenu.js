/*
  A copy of the seed menu (database/scripts/post-deployment/menu_data.sql) in the
  GET /menu shape, with the same IDs, so the menu browser can be built and
  tried before the menu endpoints (#14) are merged. Only used when
  VITE_SAMPLE_MENU=true; the real menu always comes from the backend.
*/

function category(entryId, name, children, isAvailable = true) {
  return { entryId, name, type: 'CATEGORY', priceCents: null, defaultCourseId: null, isAvailable, children }
}

function item(entryId, name, priceCents, defaultCourseId, addOns = [], isAvailable = true) {
  return { entryId, name, type: 'ITEM', priceCents, defaultCourseId, isAvailable, children: addOns }
}

function addOn(entryId, name, priceCents) {
  return { entryId, name, type: 'ADD_ON', priceCents, defaultCourseId: null, isAvailable: true, children: [] }
}

export const sampleMenu = category(1, 'Menu', [
  category(2, 'Food', [
    category(10, 'Starters', [
      item(20, 'Fries', 500, 1, [addOn(60, 'Truffle oil', 200)]),
      item(21, 'Caesar salad', 1200, 1, [addOn(61, 'Add chicken', 500)]),
      item(22, 'Wings', 900, 1, [addOn(62, 'Extra hot', 0), addOn(63, 'Blue cheese dip', 100)]),
    ]),
    category(11, 'Burgers', [
      item(40, 'Classic Burger', 1200, 2, [addOn(41, 'Cheese', 150), addOn(42, 'Bacon', 200), addOn(43, 'Avocado', 250)]),
      item(44, 'Veggie Burger', 1300, 2, [addOn(45, 'Cheese', 150)]),
    ]),
    category(12, 'Mains', [
      item(30, 'Chicken parm', 1950, 2),
      item(31, 'Carbonara', 1850, 2),
      item(32, 'Salmon', 1900, 2, [addOn(64, 'Side salad', 400)]),
    ]),
    category(13, 'Desserts', [
      item(70, 'Brownie', 700, 3, [addOn(71, 'Ice cream', 200)]),
      item(72, 'Tiramisu', 800, 3, [], false),
    ]),
    category(15, 'Brunch specials', [item(80, 'Avocado toast', 1100, 1)]),
  ]),
  category(3, 'Drinks', [category(14, 'Soft drinks', [item(50, 'Soda', 300, null), item(51, 'Lemonade', 400, null)])]),
])

function find(node, entryId) {
  if (node.entryId === entryId) return node
  for (const child of node.children) {
    const found = find(child, entryId)
    if (found) return found
  }
  return null
}

/** Stands in for GET /menu/items/{entryId}/price while VITE_SAMPLE_MENU is on. */
export function samplePrice(entryId, addOnIds) {
  const menuItem = find(sampleMenu, entryId)
  const chosen = menuItem.children.filter((child) => addOnIds.includes(child.entryId))
  return {
    entryId,
    name: menuItem.name,
    basePriceCents: menuItem.priceCents,
    addOns: chosen.map((child) => ({ addOnId: child.entryId, name: child.name, priceCents: child.priceCents })),
    unitPriceCents: chosen.reduce((sum, child) => sum + child.priceCents, menuItem.priceCents),
  }
}
