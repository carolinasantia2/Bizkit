package com.bizkit.menu;

import com.bizkit.adt.tree.LinkedMenuTree;
import com.bizkit.adt.tree.MenuNode;

/**
 * An in-memory stand-in for the database: the 32-entry demo menu from
 * menu_data.sql, with the same IDs, names, prices and display order.
 */
public class FakeMenuRepository implements MenuRepository {

    public int loads = 0;

    @Override
    public LinkedMenuTree loadMenu() {
        loads++;
        LinkedMenuTree menu = new LinkedMenuTree(MenuNode.category(1, "Menu", 1));
        menu.addChild(1, MenuNode.category(2, "Food", 1));
        menu.addChild(1, MenuNode.category(3, "Drinks", 2));
        menu.addChild(2, MenuNode.category(10, "Starters", 1));
        menu.addChild(2, MenuNode.category(11, "Burgers", 2));
        menu.addChild(2, MenuNode.category(12, "Mains", 3));
        menu.addChild(2, MenuNode.category(13, "Desserts", 4));
        menu.addChild(2, MenuNode.category(15, "Brunch specials", 5));
        menu.addChild(3, MenuNode.category(14, "Soft drinks", 1));
        menu.addChild(10, MenuNode.item(20, "Fries", 1, 500, 1, true));
        menu.addChild(10, MenuNode.item(21, "Caesar salad", 2, 1200, 1, true));
        menu.addChild(10, MenuNode.item(22, "Wings", 3, 900, 1, true));
        menu.addChild(11, MenuNode.item(40, "Classic Burger", 1, 1200, 2, true));
        menu.addChild(11, MenuNode.item(44, "Veggie Burger", 2, 1300, 2, true));
        menu.addChild(12, MenuNode.item(30, "Chicken parm", 1, 1950, 2, true));
        menu.addChild(12, MenuNode.item(31, "Carbonara", 2, 1850, 2, true));
        menu.addChild(12, MenuNode.item(32, "Salmon", 3, 1900, 2, true));
        menu.addChild(13, MenuNode.item(70, "Brownie", 1, 700, 3, true));
        menu.addChild(13, MenuNode.item(72, "Tiramisu", 2, 800, 3, false));
        menu.addChild(15, MenuNode.item(80, "Avocado toast", 1, 1100, 1, true));
        menu.addChild(14, MenuNode.item(50, "Soda", 1, 300, MenuNode.NO_COURSE, true));
        menu.addChild(14, MenuNode.item(51, "Lemonade", 2, 400, MenuNode.NO_COURSE, true));
        menu.addChild(20, MenuNode.addOn(60, "Truffle oil", 1, 200));
        menu.addChild(21, MenuNode.addOn(61, "Add chicken", 1, 500));
        menu.addChild(22, MenuNode.addOn(62, "Extra hot", 1, 0));
        menu.addChild(22, MenuNode.addOn(63, "Blue cheese dip", 2, 100));
        menu.addChild(40, MenuNode.addOn(41, "Cheese", 1, 150));
        menu.addChild(40, MenuNode.addOn(42, "Bacon", 2, 200));
        menu.addChild(40, MenuNode.addOn(43, "Avocado", 3, 250));
        menu.addChild(44, MenuNode.addOn(45, "Cheese", 1, 150));
        menu.addChild(32, MenuNode.addOn(64, "Side salad", 1, 400));
        menu.addChild(70, MenuNode.addOn(71, "Ice cream", 1, 200));
        return menu;
    }
}
