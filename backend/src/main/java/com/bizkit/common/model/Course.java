package com.bizkit.common.model;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;

/**
 * One course (Apps, Mains, Dessert) on one check, holding that check's items
 * for the course in display order.
 *
 * <p>Each check has its own Course objects; the courseId, number and name come
 * from the COURSE lookup table. An item's position in the course is its place
 * in {@link #getItems()}, starting at 0, which is what
 * ORDER_ITEM.positionInCourse stores and what Undo puts items back by.
 */
public class Course {

    private final int courseId;
    private final int courseNumber;
    private final String courseName;
    private final ListInterface<OrderItem> items;

    public Course(int courseId, int courseNumber, String courseName) {
        if (courseId <= 0 || courseNumber <= 0) {
            throw new IllegalArgumentException("courseId and courseNumber must be positive.");
        }
        if (courseName == null || courseName.isBlank() || courseName.length() > 20) {
            throw new IllegalArgumentException("courseName is required, up to 20 characters.");
        }
        this.courseId = courseId;
        this.courseNumber = courseNumber;
        this.courseName = courseName;
        this.items = new ArrayBasedList<>();
    }

    /** Adds an item at the end of the course. */
    public void addItem(OrderItem item) {
        addItem(items.size(), item);
    }

    /**
     * Inserts an item at a position; later items move down one. Used by Undo
     * to put an item back exactly where it was.
     */
    public void addItem(int position, OrderItem item) {
        if (item == null) {
            throw new IllegalArgumentException("item is required.");
        }
        if (item.getCourseId() != courseId) {
            throw new IllegalArgumentException(item + " belongs to course " + item.getCourseId()
                    + ", not course " + courseId + ". Call moveTo first.");
        }
        items.add(position, item);
    }

    /** Removes and returns the item at a position; later items move up one. */
    public OrderItem removeItem(int position) {
        return items.remove(position);
    }

    /** @return the item's position in this course, or -1 if it isn't here */
    public int positionOf(int orderItemId) {
        int position = 0;
        for (OrderItem item : items) {
            if (item.getOrderItemId() == orderItemId) {
                return position;
            }
            position++;
        }
        return -1;
    }

    /** @return the sum of the items' line totals */
    public int getSubtotalCents() {
        int total = 0;
        for (OrderItem item : items) {
            total += item.getLineTotalCents();
        }
        return total;
    }

    /** @return the items in display order (change them through this class) */
    public ListInterface<OrderItem> getItems() {
        return items;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public int getCourseId() {
        return courseId;
    }

    public int getCourseNumber() {
        return courseNumber;
    }

    public String getCourseName() {
        return courseName;
    }

    @Override
    public String toString() {
        return courseName + " " + items;
    }
}
