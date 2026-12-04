package com.bizkit.menu;

import com.bizkit.adt.tree.LinkedMenuTree;

/**
 * Loads the menu from the database. {@link JdbcMenuRepository} is the real
 * one; the tests use an in-memory stand-in.
 */
public interface MenuRepository {

    /** Every menu entry, built into the MenuTree (one root, children in display order). */
    LinkedMenuTree loadMenu();
}
