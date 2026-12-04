package com.bizkit.menu;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.adt.tree.EntryType;
import com.bizkit.adt.tree.LinkedMenuTree;
import com.bizkit.adt.tree.MenuNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

/**
 * Loads MENU_ENTRY and its subtype rows with plain JDBC and builds the
 * MenuTree.
 *
 * <p>Like the floor repository, the query has no ORDER BY: rows come back in
 * any order. The tree's {@code addChild} needs a parent before its children,
 * so the rows are attached in passes: each pass adds every row whose parent
 * is already in the tree. Siblings land in display order because addChild
 * does an ordered insert.
 */
@Repository
public class JdbcMenuRepository implements MenuRepository {

    private final JdbcTemplate jdbc;

    public JdbcMenuRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** One menu row, held until its parent is in the tree. parentEntryId is 0 for the root. */
    record MenuRow(int parentEntryId, MenuNode node) {
    }

    @Override
    public LinkedMenuTree loadMenu() {
        ListInterface<MenuRow> rows = new ArrayBasedList<>();
        jdbc.query("""
                SELECT e.entryId, e.parentEntryId, e.entryName, e.entryType, e.displayOrder,
                       i.basePrice, i.defaultCourseId, i.isAvailable, a.addOnPrice
                FROM dbo.MENU_ENTRY AS e
                LEFT JOIN dbo.MENU_ITEM AS i ON i.entryId = e.entryId
                LEFT JOIN dbo.ADD_ON AS a ON a.entryId = e.entryId
                """, rs -> {
            int id = rs.getInt("entryId");
            String name = rs.getString("entryName");
            int order = rs.getInt("displayOrder");
            MenuNode node = switch (EntryType.fromCode(rs.getString("entryType").charAt(0))) {
                case CATEGORY -> MenuNode.category(id, name, order);
                case ITEM -> {
                    Integer course = rs.getObject("defaultCourseId", Integer.class);
                    yield MenuNode.item(id, name, order, toCents(rs.getBigDecimal("basePrice")),
                            course == null ? MenuNode.NO_COURSE : course, rs.getBoolean("isAvailable"));
                }
                case ADD_ON -> MenuNode.addOn(id, name, order, toCents(rs.getBigDecimal("addOnPrice")));
            };
            Integer parent = rs.getObject("parentEntryId", Integer.class);
            rows.add(new MenuRow(parent == null ? 0 : parent, node));
        });
        return buildTree(rows);
    }

    /** Builds the tree from rows in any order. Package-private so a test can call it. */
    static LinkedMenuTree buildTree(ListInterface<MenuRow> rows) {
        MenuRow rootRow = null;
        for (MenuRow row : rows) {
            if (row.parentEntryId() == 0) {
                if (rootRow != null) {
                    throw new IllegalStateException("The menu has more than one root entry.");
                }
                rootRow = row;
            }
        }
        if (rootRow == null) {
            throw new IllegalStateException("The menu has no root entry (an entry with no parent).");
        }
        LinkedMenuTree tree = new LinkedMenuTree(rootRow.node());

        boolean[] placed = new boolean[rows.size()];
        placed[positionOf(rows, rootRow)] = true;
        int remaining = rows.size() - 1;
        while (remaining > 0) {
            int addedThisPass = 0;
            for (int i = 0; i < rows.size(); i++) {
                MenuRow row = rows.get(i);
                if (!placed[i] && tree.findById(row.parentEntryId()) != null) {
                    tree.addChild(row.parentEntryId(), row.node());
                    placed[i] = true;
                    addedThisPass++;
                }
            }
            if (addedThisPass == 0) {
                throw new IllegalStateException(remaining + " menu entries point to a parent that isn't in the menu.");
            }
            remaining -= addedThisPass;
        }
        return tree;
    }

    private static int positionOf(ListInterface<MenuRow> rows, MenuRow target) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i) == target) {
                return i;
            }
        }
        return -1;
    }

    /** DECIMAL(8,2) dollars to integer cents, e.g. 13.50 to 1350. */
    static int toCents(BigDecimal amount) {
        return amount.movePointRight(2).intValueExact();
    }
}
