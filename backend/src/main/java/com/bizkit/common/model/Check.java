package com.bizkit.common.model;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;

import java.time.LocalDateTime;

/**
 * One bill on a table (GUEST_CHECK), with its courses, items and payments.
 *
 * <p>Totals are worked out, never stored: the total walks every course's
 * items, and the paid amount walks the payments. Money is integer cents.
 *
 * <p>Every check holds all courses, in course order, even empty ones, as the
 * API's Check shape requires. A checkId of 0 means "not saved yet".
 *
 * <p>This class keeps its own data consistent; business rules such as "no
 * moves off a check that has a payment" are applied by the services, using
 * {@link #hasPayment()} and {@link #isOpen()}.
 */
public class Check {

    private int checkId;
    private int tableId;
    private final int serverId;
    private final String serverName;
    private final int openedShiftId;
    private final int guestCount;
    private CheckStatus status;
    private final LocalDateTime openedAt;
    private LocalDateTime closedAt;
    private final ListInterface<Course> courses;
    private final ListInterface<Payment> payments;

    /**
     * @param checkId    0 if not saved yet
     * @param serverName the display name shown on the check, e.g. "Maya R."
     * @param closedAt   null while OPEN; required for PAID and CLOSED
     */
    public Check(int checkId, int tableId, int serverId, String serverName, int openedShiftId,
                 int guestCount, CheckStatus status, LocalDateTime openedAt, LocalDateTime closedAt) {
        if (checkId < 0) {
            throw new IllegalArgumentException("checkId must be 0 (not saved) or positive, was " + checkId);
        }
        requirePositiveId(tableId, "tableId");
        requirePositiveId(serverId, "serverId");
        requirePositiveId(openedShiftId, "openedShiftId");
        if (serverName == null || serverName.isBlank()) {
            throw new IllegalArgumentException("serverName is required.");
        }
        if (guestCount < 1) {
            throw new IllegalArgumentException("guestCount must be at least 1, was " + guestCount);
        }
        if (status == null || openedAt == null) {
            throw new IllegalArgumentException("status and openedAt are required.");
        }
        if ((status == CheckStatus.OPEN) != (closedAt == null)) {
            throw new IllegalArgumentException("closedAt must be null for an open check and set otherwise.");
        }
        if (closedAt != null && closedAt.isBefore(openedAt)) {
            throw new IllegalArgumentException("A check can't close before it opened.");
        }
        this.checkId = checkId;
        this.tableId = tableId;
        this.serverId = serverId;
        this.serverName = serverName;
        this.openedShiftId = openedShiftId;
        this.guestCount = guestCount;
        this.status = status;
        this.openedAt = openedAt;
        this.closedAt = closedAt;
        this.courses = new ArrayBasedList<>();
        this.payments = new ArrayBasedList<>();
    }

    // ---------- courses and items ----------

    /**
     * Adds a course while building the check. Courses must be added in
     * course-number order, each once.
     */
    public void addCourse(Course course) {
        if (course == null) {
            throw new IllegalArgumentException("course is required.");
        }
        if (!courses.isEmpty()) {
            Course last = courses.get(courses.size() - 1);
            if (course.getCourseNumber() <= last.getCourseNumber()) {
                throw new IllegalArgumentException("Courses must be added in order: " + course.getCourseName()
                        + " came after " + last.getCourseName() + ".");
            }
        }
        courses.add(course);
    }

    /** @return the course with this ID, or null if the check doesn't have it */
    public Course getCourse(int courseId) {
        for (Course course : courses) {
            if (course.getCourseId() == courseId) {
                return course;
            }
        }
        return null;
    }

    /** @return the item with this ID on any course of the check, or null */
    public OrderItem findItem(int orderItemId) {
        for (Course course : courses) {
            for (OrderItem item : course.getItems()) {
                if (item.getOrderItemId() == orderItemId) {
                    return item;
                }
            }
        }
        return null;
    }

    /** @return the number of order lines across all courses */
    public int getItemCount() {
        int count = 0;
        for (Course course : courses) {
            count += course.getItems().size();
        }
        return count;
    }

    /** @return true if no course holds any item */
    public boolean hasNoItems() {
        return getItemCount() == 0;
    }

    /** @return every course, in course order */
    public ListInterface<Course> getCourses() {
        return courses;
    }

    // ---------- money ----------

    /** @return the sum of every item's line total */
    public int getTotalCents() {
        int total = 0;
        for (Course course : courses) {
            total += course.getSubtotalCents();
        }
        return total;
    }

    /** @return the sum of payments toward the total, without tips */
    public int getPaidCents() {
        int paid = 0;
        for (Payment payment : payments) {
            paid += payment.getAmountCents();
        }
        return paid;
    }

    /** @return what is still owed: total minus paid */
    public int getBalanceCents() {
        return getTotalCents() - getPaidCents();
    }

    /** @return true once any payment exists (the part-paid rule) */
    public boolean hasPayment() {
        return !payments.isEmpty();
    }

    /**
     * Records a payment. The amount can't be more than the balance. This does
     * not mark the check paid: the service does that when the balance is 0.
     */
    public void addPayment(Payment payment) {
        if (payment == null) {
            throw new IllegalArgumentException("payment is required.");
        }
        if (!isOpen()) {
            throw new IllegalStateException("Check " + checkId + " is " + status + "; only open checks take payments.");
        }
        if (checkId != 0 && payment.getCheckId() != checkId) {
            throw new IllegalArgumentException("Payment is for check " + payment.getCheckId() + ", not " + checkId + ".");
        }
        if (payment.getAmountCents() > getBalanceCents()) {
            throw new IllegalArgumentException("Payment of " + payment.getAmountCents()
                    + " is more than the balance of " + getBalanceCents() + ".");
        }
        payments.add(payment);
    }

    /** @return the payments in the order they were taken */
    public ListInterface<Payment> getPayments() {
        return payments;
    }

    // ---------- status ----------

    public boolean isOpen() {
        return status == CheckStatus.OPEN;
    }

    /** Marks an open check as paid. */
    public void markPaid(LocalDateTime when) {
        requireOpenAndValidTime(when);
        this.status = CheckStatus.PAID;
        this.closedAt = when;
    }

    /** Closes an open check that a move emptied (kept, not deleted). */
    public void close(LocalDateTime when) {
        requireOpenAndValidTime(when);
        this.status = CheckStatus.CLOSED;
        this.closedAt = when;
    }

    /** Reopens a closed check, for Undo. A paid check can't be reopened. */
    public void reopen() {
        if (status != CheckStatus.CLOSED) {
            throw new IllegalStateException("Only a closed check can be reopened; check " + checkId + " is " + status + ".");
        }
        this.status = CheckStatus.OPEN;
        this.closedAt = null;
    }

    // ---------- identity and table ----------

    /** Records the ID the database assigned on insert. Only allowed once. */
    public void assignId(int newId) {
        if (checkId != 0) {
            throw new IllegalStateException("Check already has ID " + checkId);
        }
        requirePositiveId(newId, "newId");
        this.checkId = newId;
    }

    /** Moves the whole check to another table. */
    public void moveToTable(int newTableId) {
        requirePositiveId(newTableId, "newTableId");
        this.tableId = newTableId;
    }

    // ---------- getters ----------

    /** @return the ID, or 0 if not saved yet */
    public int getCheckId() {
        return checkId;
    }

    public int getTableId() {
        return tableId;
    }

    public int getServerId() {
        return serverId;
    }

    public String getServerName() {
        return serverName;
    }

    public int getOpenedShiftId() {
        return openedShiftId;
    }

    public int getGuestCount() {
        return guestCount;
    }

    public CheckStatus getStatus() {
        return status;
    }

    public LocalDateTime getOpenedAt() {
        return openedAt;
    }

    /** @return the closing time, or null while open */
    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    // ---------- equality ----------

    /** Saved checks are equal by ID; an unsaved check (ID 0) only equals itself. */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Check check)) {
            return false;
        }
        return checkId != 0 && checkId == check.checkId;
    }

    @Override
    public int hashCode() {
        return checkId != 0 ? Integer.hashCode(checkId) : System.identityHashCode(this);
    }

    @Override
    public String toString() {
        return "Check " + checkId + " (table " + tableId + ", " + status + ")";
    }

    private void requireOpenAndValidTime(LocalDateTime when) {
        if (!isOpen()) {
            throw new IllegalStateException("Check " + checkId + " is already " + status + ".");
        }
        if (when == null || when.isBefore(openedAt)) {
            throw new IllegalArgumentException("The time is required and can't be before the check opened.");
        }
    }

    private static void requirePositiveId(int value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be a positive ID, was " + value);
        }
    }
}
