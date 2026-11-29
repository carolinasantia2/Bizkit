package com.bizkit.common.model;

/**
 * One add-on chosen on an order item (an ORDER_ITEM_ADD_ON row joined with
 * the add-on's name), such as Bacon on a burger. The price is the one charged
 * when the item was ordered, so later menu changes don't affect it.
 */
public final class AddOnChoice {

    private final int addOnId;
    private final String name;
    private final int priceCents;

    public AddOnChoice(int addOnId, String name, int priceCents) {
        if (addOnId <= 0) {
            throw new IllegalArgumentException("addOnId must be a positive ID, was " + addOnId);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name is required.");
        }
        if (priceCents < 0) {
            throw new IllegalArgumentException("priceCents can't be negative, was " + priceCents);
        }
        this.addOnId = addOnId;
        this.name = name;
        this.priceCents = priceCents;
    }

    public int getAddOnId() {
        return addOnId;
    }

    public String getName() {
        return name;
    }

    /** @return the add-on's price when ordered (0 for free add-ons) */
    public int getPriceCents() {
        return priceCents;
    }

    @Override
    public String toString() {
        return name + " (" + priceCents + " cents)";
    }
}
