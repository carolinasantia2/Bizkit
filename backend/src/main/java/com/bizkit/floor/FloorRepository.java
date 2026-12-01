package com.bizkit.floor;

import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.CheckStatus;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.DiningTable;
import com.bizkit.common.model.Payment;

import java.time.LocalDateTime;

/**
 * Everything the floor needs from the database. {@link JdbcFloorRepository}
 * is the real one; the tests use an in-memory stand-in.
 */
public interface FloorRepository {

    /** A piece of database work that runs inside one transaction. */
    @FunctionalInterface
    interface Work<T> {
        T run();
    }

    /** Runs the work in one transaction: all of it is saved, or none of it. */
    <T> T inTransaction(Work<T> work);

    /** The COURSE lookup (Apps, Mains, Dessert), as empty courses in course order. */
    ListInterface<Course> loadCourses();

    /**
     * Every dining table, in table-number order, each with its open checks in
     * label order, and each check with all courses, items, add-ons and payments.
     *
     * @param courses the COURSE lookup from {@link #loadCourses()}
     */
    ListInterface<DiningTable> loadFloor(ListInterface<Course> courses);

    /** @return the ID of the one open shift */
    int currentShiftId();

    /**
     * Looks up a check that may not be on the floor (paid or closed checks
     * aren't held in memory).
     *
     * @return the check's status, or null if no such check exists
     */
    CheckStatus findCheckStatus(int checkId);

    /** @return the ID of the check an order item is on, or 0 if the item doesn't exist */
    int findItemCheckId(int orderItemId);

    /** Inserts a new check (ID 0) and returns the ID the database gave it. */
    int insertCheck(Check check);

    /** Saves a check's status and closing time. */
    void updateCheckStatus(Check check);

    /** Saves where every item in one course of a check is: check, course and position. */
    void saveCourse(Check check, Course course);

    /** Writes one ITEM_TRANSFER row. */
    void insertTransfer(int orderItemId, int fromCheckId, int toCheckId, int fromCourseId, int toCourseId,
                        int employeeId, LocalDateTime transferredAt);

    /** Inserts a payment (ID 0) with its card or cash row, and returns its new ID. */
    int insertPayment(Payment payment);
}
