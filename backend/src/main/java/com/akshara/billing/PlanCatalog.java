package com.akshara.billing;

import java.util.List;

import com.akshara.platform.Plan;

/**
 * The plans Akshara sells, kept in code (one place to change). Akshara sells one plan with every feature, priced by
 * the size of the school: a fixed yearly price for each slab of students, before GST (no GST is charged while
 * Akshara is not registered). The slabs are the launch prices the owner chose on 2026-12-21, set just below the
 * cheapest published rival at every size. A month costs a tenth of the yearly price.
 *
 * <p>Schools that signed up on the older Growth and Enterprise plans keep their plan code, but every plan now has the
 * same features, no limits and the same slab prices; only {@link #offered()} plans can be chosen. Feature codes are
 * translated by the web app.
 */
public final class PlanCatalog {

    /**
     * One price slab: schools with up to {@code upToStudents} students (and more than the slab before) pay
     * {@code yearlyPricePaise} a year.
     */
    public record Slab(int upToStudents, long yearlyPricePaise) {
    }

    /** Launch prices per school per year, in paise, by school size. */
    static final List<Slab> SLABS = List.of(
            new Slab(150, 9_999_00),
            new Slab(350, 14_999_00),
            new Slab(700, 17_999_00),
            new Slab(1_500, 24_999_00),
            new Slab(2_500, 39_999_00));

    /** Above the largest slab: its price plus this much a year for each further student. */
    static final long ABOVE_TOP_SLAB_PER_STUDENT_PAISE = 16_00;

    /**
     * One plan. {@code maxStudents} and {@code maxBranches} are null for "unlimited". {@code features} are included,
     * {@code notIncluded} are shown crossed out on the school's Billing page. {@code rank} orders the plans (a higher
     * rank is an upgrade). {@code offered}: whether a school can choose it.
     */
    public record PlanInfo(Plan plan, int rank, boolean offered, Integer maxStudents, Integer maxBranches,
            List<String> features, List<String> notIncluded, boolean popular) {

        /** Whether this plan covers that many students. */
        public boolean covers(int students) {
            return maxStudents == null || students <= maxStudents;
        }

        /** The price of one period of the cycle for a school billed for that many students, before GST. */
        public long pricePaise(int students, BillingCycle cycle) {
            return cycle.periodPricePaise(yearlyPricePaise(students));
        }
    }

    private static final List<String> ALL_FEATURES = List.of("all_modules", "fees_online", "parent_app",
            "exams_timetable", "transport_library", "report_cards", "whatsapp_credits", "email_support");

    private static final List<PlanInfo> PLANS = List.of(
            new PlanInfo(Plan.STARTER, 0, true, null, null, ALL_FEATURES, List.of(), true),
            new PlanInfo(Plan.GROWTH, 1, false, null, null, ALL_FEATURES, List.of(), false),
            new PlanInfo(Plan.ENTERPRISE, 2, false, null, null, ALL_FEATURES, List.of(), false));

    private PlanCatalog() {
    }

    /** Every plan, including the ones schools can no longer choose. */
    public static List<PlanInfo> all() {
        return PLANS;
    }

    /** The plans a school can choose. */
    public static List<PlanInfo> offered() {
        return PLANS.stream().filter(PlanInfo::offered).toList();
    }

    public static PlanInfo of(Plan plan) {
        return PLANS.stream().filter(p -> p.plan() == plan).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown plan " + plan));
    }

    public static List<Slab> slabs() {
        return SLABS;
    }

    /** The yearly price for a school of that many students (at least one), before GST. */
    public static long yearlyPricePaise(int students) {
        int n = Math.max(1, students);
        for (Slab slab : SLABS) {
            if (n <= slab.upToStudents()) {
                return slab.yearlyPricePaise();
            }
        }
        Slab top = SLABS.get(SLABS.size() - 1);
        return Math.addExact(top.yearlyPricePaise(),
                Math.multiplyExact((long) (n - top.upToStudents()), ABOVE_TOP_SLAB_PER_STUDENT_PAISE));
    }
}
