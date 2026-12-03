package com.bizkit.floor;

import com.bizkit.adt.list.ArrayBasedList;
import com.bizkit.adt.list.ListInterface;
import com.bizkit.common.model.AddOnChoice;
import com.bizkit.common.model.Check;
import com.bizkit.common.model.CheckStatus;
import com.bizkit.common.model.Course;
import com.bizkit.common.model.DiningTable;
import com.bizkit.common.model.ItemStatus;
import com.bizkit.common.model.OrderItem;
import com.bizkit.common.model.Payment;

import java.time.LocalDateTime;

/**
 * An in-memory stand-in for the database, holding the same demo floor as
 * checks_orders_data.sql (open checks 3 to 7; paid checks 1 and 2). Every
 * load builds a fresh copy, like reading the database again, so the tests can
 * check that a failed change is rolled back.
 */
public class FakeFloorRepository implements FloorRepository {

    static final LocalDateTime DAY = LocalDateTime.of(2026, 12, 4, 0, 0);

    int nextCheckId = 8;
    int nextPaymentId = 3;
    int transfersWritten = 0;
    int checksSaved = 0;
    int loads = 0;
    /** Set to make the next transfer write fail, to test the rollback. */
    boolean failNextTransfer = false;
    /** Status of checks that left the floor: [checkId, status letter]. */
    final ListInterface<int[]> statuses = new ArrayBasedList<>();

    public FakeFloorRepository() {
        statuses.add(new int[] { 1, 'P' });
        statuses.add(new int[] { 2, 'P' });
    }

    @Override
    public <T> T inTransaction(Work<T> work) {
        return work.run();
    }

    @Override
    public ListInterface<Course> loadCourses() {
        ListInterface<Course> courses = new ArrayBasedList<>();
        courses.add(new Course(1, 1, "Apps"));
        courses.add(new Course(2, 2, "Mains"));
        courses.add(new Course(3, 3, "Dessert"));
        return courses;
    }

    @Override
    public ListInterface<DiningTable> loadFloor(ListInterface<Course> courses) {
        loads++;
        String[] areas = { "Main dining", "Main dining", "Main dining", "Main dining", "Patio", "Patio", "Bar", "Bar" };
        ListInterface<DiningTable> tables = new ArrayBasedList<>();
        for (int n = 1; n <= 8; n++) {
            tables.add(new DiningTable(n, n, areas[n - 1], 4));
        }
        Check c3 = check(courses, 3, 2, 2, "Maya R.", 3, 11, 5);
        add(c3, 7, 21, "Caesar salad", 1, 1200, ItemStatus.SENT);
        add(c3, 8, 30, "Chicken parm", 2, 1950, ItemStatus.HELD);
        add(c3, 9, 31, "Carbonara", 2, 1850, ItemStatus.HELD);

        Check c4 = check(courses, 4, 4, 1, "Jordan L.", 4, 10, 50);
        add(c4, 11, 20, "Fries", 1, 500, ItemStatus.SENT);
        add(c4, 12, 50, "Soda", 1, 300, ItemStatus.SENT);
        OrderItem burger = item(10, 4, 40, "Classic Burger", 2, 1200, ItemStatus.SENT,
                new AddOnChoice(41, "Cheese", 150), new AddOnChoice(43, "Avocado", 250));
        c4.getCourse(2).addItem(burger);

        Check c5 = check(courses, 5, 5, 3, "Sam C.", 2, 11, 10);
        c5.getCourse(1).addItem(item(13, 5, 22, "Wings", 1, 900, ItemStatus.SENT,
                new AddOnChoice(62, "Extra hot", 0), new AddOnChoice(63, "Blue cheese dip", 100)));
        add(c5, 14, 44, "Veggie Burger", 2, 1300, ItemStatus.HELD);
        add(c5, 15, 70, "Brownie", 3, 700, ItemStatus.HELD);

        Check c6 = check(courses, 6, 5, 3, "Sam C.", 2, 11, 12);
        c6.getCourse(1).addItem(item(18, 6, 20, "Fries", 1, 500, ItemStatus.SENT, new AddOnChoice(60, "Truffle oil", 200)));
        add(c6, 19, 51, "Lemonade", 1, 400, ItemStatus.SENT);
        add(c6, 16, 31, "Carbonara", 2, 1850, ItemStatus.HELD);
        c6.getCourse(2).addItem(item(17, 6, 40, "Classic Burger", 2, 1200, ItemStatus.HELD, new AddOnChoice(42, "Bacon", 200)));

        Check c7 = check(courses, 7, 8, 2, "Maya R.", 1, 11, 20);
        add(c7, 20, 50, "Soda", 1, 300, ItemStatus.HELD);
        add(c7, 21, 80, "Avocado toast", 1, 1100, ItemStatus.HELD);

        Check[] open = { c3, c4, c5, c6, c7 };
        for (Check check : open) {
            if (statusOf(check.getCheckId()) == 0) {
                tables.get(check.getTableId() - 1).addCheck(check);
            }
        }
        return tables;
    }

    private static Check check(ListInterface<Course> courses, int id, int tableId, int serverId, String serverName,
                               int guests, int hour, int minute) {
        Check check = new Check(id, tableId, serverId, serverName, 1, guests, CheckStatus.OPEN,
                DAY.withHour(hour).withMinute(minute), null);
        for (Course course : courses) {
            check.addCourse(new Course(course.getCourseId(), course.getCourseNumber(), course.getCourseName()));
        }
        return check;
    }

    private static void add(Check check, int id, int menuItemId, String name, int courseId, int price, ItemStatus status) {
        check.getCourse(courseId).addItem(item(id, check.getCheckId(), menuItemId, name, courseId, price, status));
    }

    private static OrderItem item(int id, int checkId, int menuItemId, String name, int courseId, int price,
                                  ItemStatus status, AddOnChoice... addOns) {
        ListInterface<AddOnChoice> list = new ArrayBasedList<>();
        for (AddOnChoice addOn : addOns) {
            list.add(addOn);
        }
        return new OrderItem(id, checkId, menuItemId, name, courseId, 1, price, list, status, null, DAY.withHour(11));
    }

    @Override
    public int currentShiftId() {
        return 1;
    }

    @Override
    public CheckStatus findCheckStatus(int checkId) {
        int code = statusOf(checkId);
        if (code != 0) {
            return CheckStatus.fromDbCode((char) code);
        }
        return checkId >= 1 && checkId < nextCheckId ? CheckStatus.OPEN : null;
    }

    @Override
    public int findItemCheckId(int orderItemId) {
        // Items 1 to 6 are on the paid checks 1 and 2.
        if (orderItemId >= 1 && orderItemId <= 2) {
            return 1;
        }
        if (orderItemId >= 3 && orderItemId <= 6) {
            return 2;
        }
        return 0;
    }

    @Override
    public int insertCheck(Check check) {
        return nextCheckId++;
    }

    @Override
    public void updateCheckStatus(Check check) {
        for (int i = 0; i < statuses.size(); i++) {
            if (statuses.get(i)[0] == check.getCheckId()) {
                statuses.remove(i);
                break;
            }
        }
        if (check.getStatus() != CheckStatus.OPEN) {
            statuses.add(new int[] { check.getCheckId(), check.getStatus().getDbCode() });
        }
    }

    @Override
    public void saveCourse(Check check, Course course) {
        checksSaved++;
    }

    @Override
    public void insertTransfer(int orderItemId, int fromCheckId, int toCheckId, int fromCourseId, int toCourseId,
                               int employeeId, LocalDateTime transferredAt) {
        if (failNextTransfer) {
            failNextTransfer = false;
            throw new IllegalStateException("Simulated database failure");
        }
        transfersWritten++;
    }

    @Override
    public int insertPayment(Payment payment) {
        return nextPaymentId++;
    }

    private int statusOf(int checkId) {
        for (int[] status : statuses) {
            if (status[0] == checkId) {
                return status[1];
            }
        }
        return 0;
    }
}
