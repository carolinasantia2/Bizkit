package com.bizkit.common.model;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;

import java.time.LocalDateTime;

/**
 * One line on a check (ORDER_ITEM): a menu item, its add-ons, its course and
 * its kitchen status.
 *
 * <p>Prices are integer cents. {@code unitPriceCents} is the item's own price
 * when ordered; each add-on keeps its own price. The API's unitPriceCents is
 * {@link #getUnitPriceWithAddOnsCents()}, worked out here, not stored.
 *
 * <p>The item's position in its course is not a field: it is the item's place
 * in its Course's List, so the two can never disagree. The repository writes
 * that place to ORDER_ITEM.positionInCourse.
 *
 * <p>An orderItemId of 0 means "not saved yet": the database assigns the real
 * ID on insert, and the repository then calls {@link #assignId(int)}.
 */
public class OrderItem {

    private int orderItemId;
    private int checkId;
    private final int menuItemId;
    private final String name;
    private int courseId;
    private final int quantity;
    private final int unitPriceCents;
    private final ListInterface<AddOnChoice> addOns;
    private ItemStatus status;
    private final String specialRequest;
    private final LocalDateTime addedAt;
    private String movedFrom;

    /**
     * @param orderItemId    0 if not saved yet
     * @param addOns         the chosen add-ons; null or empty for none
     * @param specialRequest null if none; up to 120 characters
     */
    public OrderItem(int orderItemId, int checkId, int menuItemId, String name, int courseId,
                     int quantity, int unitPriceCents, ListInterface<AddOnChoice> addOns,
                     ItemStatus status, String specialRequest, LocalDateTime addedAt) {
        if (orderItemId < 0) {
            throw new IllegalArgumentException("orderItemId must be 0 (not saved) or positive, was " + orderItemId);
        }
        requirePositiveId(checkId, "checkId");
        requirePositiveId(menuItemId, "menuItemId");
        requirePositiveId(courseId, "courseId");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required.");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("quantity must be at least 1, was " + quantity);
        }
        if (unitPriceCents < 0) {
            throw new IllegalArgumentException("unitPriceCents can't be negative, was " + unitPriceCents);
        }
        if (status == null || addedAt == null) {
            throw new IllegalArgumentException("status and addedAt are required.");
        }
        if (specialRequest != null && specialRequest.length() > 120) {
            throw new IllegalArgumentException("specialRequest is limited to 120 characters.");
        }
        this.orderItemId = orderItemId;
        this.checkId = checkId;
        this.menuItemId = menuItemId;
        this.name = name;
        this.courseId = courseId;
        this.quantity = quantity;
        this.unitPriceCents = unitPriceCents;
        this.addOns = new ArrayBasedList<>();
        if (addOns != null) {
            for (AddOnChoice addOn : addOns) {
                this.addOns.add(addOn);
            }
        }
        this.status = status;
        this.specialRequest = specialRequest;
        this.addedAt = addedAt;
        this.movedFrom = null;
    }

    // ---------- money ----------

    /** @return the item's price plus every add-on's price, for one unit */
    public int getUnitPriceWithAddOnsCents() {
        int total = unitPriceCents;
        for (AddOnChoice addOn : addOns) {
            total += addOn.getPriceCents();
        }
        return total;
    }

    /** @return (item price + add-ons) x quantity */
    public int getLineTotalCents() {
        return getUnitPriceWithAddOnsCents() * quantity;
    }

    // ---------- changes ----------

    /** Records the ID the database assigned on insert. Only allowed once. */
    public void assignId(int newId) {
        if (orderItemId != 0) {
            throw new IllegalStateException("Order item already has ID " + orderItemId);
        }
        requirePositiveId(newId, "newId");
        this.orderItemId = newId;
    }

    /** Moves the item to another check and/or course (a move, merge or split). */
    public void moveTo(int newCheckId, int newCourseId) {
        requirePositiveId(newCheckId, "newCheckId");
        requirePositiveId(newCourseId, "newCourseId");
        this.checkId = newCheckId;
        this.courseId = newCourseId;
    }

    /** Sends a held item to the kitchen. Sending a sent item does nothing. */
    public void markSent() {
        this.status = ItemStatus.SENT;
    }

    /**
     * Sets the tag shown on the item, such as "Merged from Table 2", or null
     * to clear it. Undo passes back the previous tag.
     */
    public void setMovedFrom(String movedFrom) {
        this.movedFrom = movedFrom;
    }

    // ---------- getters ----------

    /** @return the ID, or 0 if not saved yet */
    public int getOrderItemId() {
        return orderItemId;
    }

    public int getCheckId() {
        return checkId;
    }

    public int getMenuItemId() {
        return menuItemId;
    }

    public String getName() {
        return name;
    }

    public int getCourseId() {
        return courseId;
    }

    public int getQuantity() {
        return quantity;
    }

    /** @return the item's own price when ordered, without add-ons */
    public int getUnitPriceCents() {
        return unitPriceCents;
    }

    /** @return the chosen add-ons (read them, don't change them) */
    public ListInterface<AddOnChoice> getAddOns() {
        return addOns;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public boolean isSent() {
        return status == ItemStatus.SENT;
    }

    /** @return the special request, or null */
    public String getSpecialRequest() {
        return specialRequest;
    }

    public LocalDateTime getAddedAt() {
        return addedAt;
    }

    /** @return the tag such as "Merged from Table 2", or null */
    public String getMovedFrom() {
        return movedFrom;
    }

    // ---------- equality ----------

    /**
     * Two saved items are equal when they have the same ID, so the List's
     * contains and indexOf can find an item. An unsaved item (ID 0) is only
     * equal to itself.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof OrderItem item)) {
            return false;
        }
        return orderItemId != 0 && orderItemId == item.orderItemId;
    }

    @Override
    public int hashCode() {
        return orderItemId != 0 ? Integer.hashCode(orderItemId) : System.identityHashCode(this);
    }

    @Override
    public String toString() {
        return name + " (item " + orderItemId + ")";
    }

    private static void requirePositiveId(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be a positive ID, was " + value);
        }
    }
}
