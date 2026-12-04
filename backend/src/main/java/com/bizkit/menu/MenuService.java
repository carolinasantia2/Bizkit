package com.bizkit.menu;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.adt.tree.EntryType;
import com.bizkit.adt.tree.MenuNode;
import com.bizkit.adt.tree.MenuTreeInterface;
import com.bizkit.common.api.ApiShapes.AddOnChoiceResponse;
import com.bizkit.common.error.ApiException;
import com.bizkit.common.error.ErrorCodes;
import com.bizkit.menu.MenuDtos.MenuNodeResponse;
import com.bizkit.menu.MenuDtos.PriceResponse;
import org.springframework.stereotype.Service;

/**
 * The menu endpoints, and the MenuTree everyone else uses: the order service
 * prices items with it, and the shift report gets its category totals from it.
 *
 * <p>The menu is loaded from the database into the MenuTree on first use and
 * kept in memory, the same way the floor service keeps the floor.
 */
@Service
public class MenuService {

    private final MenuRepository repository;
    private MenuTreeInterface tree;

    public MenuService(MenuRepository repository) {
        this.repository = repository;
    }

    /** The loaded MenuTree. */
    public synchronized MenuTreeInterface tree() {
        if (tree == null) {
            tree = repository.loadMenu();
        }
        return tree;
    }

    // ======================================================================
    // GET /menu
    // ======================================================================

    /** The whole menu as nested MenuNodes, built by a recursive walk of the tree. */
    public MenuNodeResponse getMenu() {
        return toResponse(tree().getRoot());
    }

    private static MenuNodeResponse toResponse(MenuNode node) {
        ListInterface<MenuNode> children = node.getChildren();
        MenuNodeResponse[] childResponses = new MenuNodeResponse[children.size()];
        int i = 0;
        for (MenuNode child : children) {
            childResponses[i++] = toResponse(child); // recursive case: each subtree
        }
        boolean isCategory = node.getType() == EntryType.CATEGORY;
        Integer course = node.getDefaultCourseId() == MenuNode.NO_COURSE ? null : node.getDefaultCourseId();
        return new MenuNodeResponse(
                node.getEntryId(),
                node.getName(),
                node.getType().name(),
                isCategory ? null : node.getPriceCents(),
                course,
                node.isAvailable(),
                childResponses);
    }

    // ======================================================================
    // GET /menu/items/{entryId}/price
    // ======================================================================

    /** The item's price with the chosen add-ons, from the tree's recursive priceWithAddOns. */
    public PriceResponse price(int entryId, int[] addOnIds) {
        MenuTreeInterface menu = tree();
        int[] chosen = addOnIds == null ? new int[0] : addOnIds;
        MenuNode item = requireEntry(menu, entryId);
        for (int addOnId : chosen) {
            requireEntry(menu, addOnId);
        }
        if (item.getType() != EntryType.ITEM) {
            throw ApiException.validationFailed(item.getName() + " is a " + item.getType() + ", not an item.");
        }
        int unitPrice;
        try {
            unitPrice = menu.priceWithAddOns(entryId, chosen);
        } catch (IllegalArgumentException e) {
            throw ApiException.validationFailed(e.getMessage());
        }
        ListInterface<MenuNode> addOns = distinctEntries(menu, chosen);
        AddOnChoiceResponse[] addOnResponses = new AddOnChoiceResponse[addOns.size()];
        int i = 0;
        for (MenuNode addOn : addOns) {
            addOnResponses[i++] = new AddOnChoiceResponse(addOn.getEntryId(), addOn.getName(), addOn.getPriceCents());
        }
        return new PriceResponse(item.getEntryId(), item.getName(), item.getPriceCents(), addOnResponses, unitPrice);
    }

    // ======================================================================
    // Helpers, also used by the order service
    // ======================================================================

    /** The entry, or 404 MENU_ENTRY_NOT_FOUND. */
    public static MenuNode requireEntry(MenuTreeInterface menu, int entryId) {
        MenuNode node = menu.findById(entryId);
        if (node == null) {
            throw ApiException.notFound(ErrorCodes.MENU_ENTRY_NOT_FOUND, "Menu entry " + entryId + " does not exist.");
        }
        return node;
    }

    /** The entries for these IDs in the order given, each once (a repeated ID counts once). */
    public static ListInterface<MenuNode> distinctEntries(MenuTreeInterface menu, int[] ids) {
        ListInterface<MenuNode> nodes = new ArrayBasedList<>();
        for (int id : ids) {
            MenuNode node = requireEntry(menu, id);
            if (!nodes.contains(node)) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    /**
     * Parses a comma-separated list of IDs such as "41,42". Null or blank means
     * none.
     *
     * @throws ApiException 400 if a part isn't a whole number
     */
    public static int[] parseIds(String text, String parameterName) {
        if (text == null || text.isBlank()) {
            return new int[0];
        }
        String[] parts = text.split(",");
        int[] ids = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                ids[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                throw ApiException.validationFailed(parameterName + " must be a comma-separated list of IDs, got '"
                        + parts[i].trim() + "'.");
            }
        }
        return ids;
    }
}
