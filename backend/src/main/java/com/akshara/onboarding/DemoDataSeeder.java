package com.akshara.onboarding;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.akshara.academics.AcademicsService;
import com.akshara.admissions.AdmissionsService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.identity.UserService;
import com.akshara.platform.Board;
import com.akshara.platform.Plan;
import com.akshara.platform.TenantDirectory;
import com.akshara.platform.TenantStatus;
import com.akshara.shared.TenantContext;
import com.akshara.students.StudentService;

/**
 * Local development and staging only: creates a demo school with one person per standard role, its classes, subjects
 * and academic years, and about sixty students (see {@link DemoSchoolData}). The password comes from configuration
 * (Secrets Manager in AWS) and is never written in the repository. Runs once: an existing demo school is left alone.
 */
@Component
@ConditionalOnProperty(name = "akshara.demo.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    static final String DEMO_CODE = "demo";
    static final String DEMO_DOMAIN = "@demo.rapolus.test";

    record DemoPerson(String name, String email, String role) {
    }

    static final List<DemoPerson> PEOPLE = List.of(
            new DemoPerson("Lakshmi Iyer", "principal" + DEMO_DOMAIN, "PRINCIPAL"),
            new DemoPerson("Ravi Kumar", "teacher" + DEMO_DOMAIN, "TEACHER"),
            new DemoPerson("Meena Reddy", "accounts" + DEMO_DOMAIN, "ACCOUNTANT"),
            new DemoPerson("Suresh Rao", "frontoffice" + DEMO_DOMAIN, "FRONT_OFFICE"),
            new DemoPerson("Anitha Sharma", "parent" + DEMO_DOMAIN, "PARENT"),
            new DemoPerson("Arjun Sharma", "student" + DEMO_DOMAIN, "STUDENT"));

    private final SchoolProvisioning provisioning;
    private final TenantDirectory tenants;
    private final UserService users;
    private final PasswordEncoder passwordEncoder;
    private final String password;
    private final AcademicsService academics;
    private final StudentService students;
    private final TransactionTemplate tx;
    private final AdmissionsService admissions;
    private final DemoAttendanceData attendanceData;
    private final DemoFeesData fees;
    private final DemoStaffData staffData;
    private final DemoCommunicationData communicationData;
    private final DemoTimetableHomeworkData timetableHomeworkData;
    private final DemoBillingData billing;
    private final DemoPrivacyData privacy;
    private final DemoPortalData portalData;
    private final DemoLibraryData libraryData;
    private final DemoPayrollData payrollData;
    private final DemoExamsData examsData;
    private final DemoChatData chatData;
    private final DemoLessonsData lessonsData;
    private final DemoTransportData transportData;
    private final DemoCertificatesData certificatesData;
    private final DemoFrontOfficeData frontOfficeData;
    private final DemoAccountsData accountsData;
    private final DemoHealthData healthData;
    private final DemoHostelData hostelData;
    private final DemoInventoryData inventoryData;
    private final DemoGovReportData govReportData;
    private final DemoAssistData assistData;
    private final boolean showcase;

    public DemoDataSeeder(SchoolProvisioning provisioning, TenantDirectory tenants, UserService users,
            PasswordEncoder passwordEncoder, @Value("${akshara.demo.password:}") String password,
            AcademicsService academics, StudentService students, PlatformTransactionManager transactionManager,
            AdmissionsService admissions, DemoAttendanceData attendanceData, DemoFeesData fees,
            DemoStaffData staffData, DemoCommunicationData communicationData,
            DemoTimetableHomeworkData timetableHomeworkData, DemoBillingData billing, DemoPrivacyData privacy,
            DemoPortalData portalData, DemoLibraryData libraryData, DemoPayrollData payrollData,
            DemoExamsData examsData, DemoChatData chatData, DemoLessonsData lessonsData,
            DemoTransportData transportData, DemoCertificatesData certificatesData, DemoFrontOfficeData frontOfficeData,
            DemoAccountsData accountsData, DemoHealthData healthData,
            DemoHostelData hostelData,
            DemoInventoryData inventoryData,
            DemoGovReportData govReportData,
            DemoAssistData assistData,
            @Value("${akshara.demo.showcase:false}") boolean showcase) {
        this.provisioning = provisioning;
        this.tenants = tenants;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
        this.academics = academics;
        this.students = students;
        this.tx = new TransactionTemplate(transactionManager);
        this.admissions = admissions;
        this.attendanceData = attendanceData;
        this.fees = fees;
        this.staffData = staffData;
        this.communicationData = communicationData;
        this.timetableHomeworkData = timetableHomeworkData;
        this.billing = billing;
        this.privacy = privacy;
        this.portalData = portalData;
        this.libraryData = libraryData;
        this.payrollData = payrollData;
        this.examsData = examsData;
        this.chatData = chatData;
        this.lessonsData = lessonsData;
        this.transportData = transportData;
        this.certificatesData = certificatesData;
        this.frontOfficeData = frontOfficeData;
        this.accountsData = accountsData;
        this.healthData = healthData;
        this.hostelData = hostelData;
        this.inventoryData = inventoryData;
        this.govReportData = govReportData;
        this.assistData = assistData;
        this.showcase = showcase;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password.length() < 10) {
            log.warn("Demo data is enabled but akshara.demo.password is missing or shorter than 10 characters; skipping");
            return;
        }
        var existing = tenants.findByCode(DEMO_CODE);
        if (existing.isPresent()) {
            // The showcase extras can be switched on for a demo school seeded earlier.
            showcase(existing.get().id());
            alignPasswords(existing.get().id());
            return;
        }
        Actor seeder = new Actor(null, "Demo data");
        var school = provisioning.provision(new SchoolProvisioning.NewSchool("Rapolus Demo School", DEMO_CODE,
                Board.CBSE, "Hyderabad", Plan.STARTER, "Priya Nair", "admin" + DEMO_DOMAIN, password),
                TenantStatus.TRIAL, Instant.now().plus(30, ChronoUnit.DAYS), seeder);
        String hash = passwordEncoder.encode(password);
        Map<String, UUID> userIds = new HashMap<>();
        TenantContext.runAs(school.tenant().id(), () -> {
            PEOPLE.forEach(p -> userIds.put(p.email(),
                    users.createUser(p.name(), p.email(), hash, List.of(p.role()), seeder).getId()));
            return null;
        });
        Integer studentCount = TenantContext.runAs(school.tenant().id(), () -> tx.execute(status ->
                new DemoSchoolData(academics, students, seeder).seed(userIds.get("teacher" + DEMO_DOMAIN),
                        "parent" + DEMO_DOMAIN, "student" + DEMO_DOMAIN)));
        log.info("Seeded demo school '{}' with {} people and {} students", DEMO_CODE, PEOPLE.size() + 1,
                studentCount);
        new DemoAdmissionsData(admissions, academics, tx).seed(school.tenant().id(),
                userIds.get("frontoffice" + DEMO_DOMAIN), userIds.get("principal" + DEMO_DOMAIN));
        log.info("Seeded {} demo attendance registers", attendanceData.seed(school.tenant().id(), userIds));
        TenantContext.runAs(school.tenant().id(), () -> tx.execute(status -> fees.seed(
                new Actor(userIds.get("accounts" + DEMO_DOMAIN), "Meena Reddy"))));
        // Timetables first: their subject teachers then get staff profiles with everyone else.
        log.info("Seeded demo timetables and homework: {}",
                timetableHomeworkData.seed(school.tenant().id(), userIds, hash));
        log.info("Seeded {} demo staff profiles",
                staffData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded {} demo circulars and the calendar", communicationData.seed(school.tenant().id(), userIds));
        billing.seed(school.tenant().id());
        TenantContext.runAs(school.tenant().id(), () -> tx.execute(status -> privacy.seed(userIds)));
        log.info("Seeded {} demo child leave requests", portalData.seed(school.tenant().id(), userIds));
        log.info("Seeded {} demo library copies",
                libraryData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded {} demo hostel boarders (before payroll, so the warden gets a salary structure)",
                hostelData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded demo payroll for {}", payrollData.seed(school.tenant().id(), userIds, school.adminUserId()));
        log.info("Seeded demo exams with {} marks", examsData.seed(school.tenant().id(), userIds));
        log.info("Seeded demo messages and a PTM with {} bookings", chatData.seed(school.tenant().id(), userIds));
        log.info("Seeded demo lessons with {} lesson plans", lessonsData.seed(school.tenant().id(), userIds));
        log.info("Seeded {} demo students on the buses",
                transportData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded {} demo certificates", certificatesData.seed(school.tenant().id(), userIds));
        log.info("Seeded {} demo visitors at the front office",
                frontOfficeData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded demo accounts with {} expenses",
                accountsData.seed(school.tenant().id(), userIds, school.adminUserId()));
        log.info("Seeded {} demo inventory items",
                inventoryData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded {} demo medical records and the safety registers",
                healthData.seed(school.tenant().id(), userIds, school.adminUserId(), hash));
        log.info("Seeded government fields for {} demo students", govReportData.seed(school.tenant().id(), userIds));
        log.info("Seeded demo assistance with {} students on the watch list",
                assistData.seed(school.tenant().id(), userIds, school.adminUserId()));
        showcase(school.tenant().id());
    }

    /**
     * For the demo school shared with people trying the app (akshara.demo.showcase): a second section in every class
     * and a class teacher for each section. Does nothing unless switched on, and nothing twice.
     */
    /** A changed DEMO_PASSWORD reaches every demo sign-in on the next start. */
    private void alignPasswords(UUID tenantId) {
        String hash = passwordEncoder.encode(password);
        int changed = TenantContext.runAs(tenantId, () -> tx.execute(status -> users.alignPasswords(DEMO_DOMAIN,
                h -> passwordEncoder.matches(password, h), hash, new Actor(null, "Demo data"))));
        if (changed > 0) {
            log.info("Demo school: set the demo password on {} sign-ins", changed);
        }
    }

    private void showcase(UUID tenantId) {
        if (!showcase) {
            return;
        }
        Integer added = TenantContext.runAs(tenantId, () -> tx.execute(status ->
                new DemoShowcaseData(academics, students, staffData.staffService(), passwordEncoder.encode(password),
                        new Actor(null, "Demo data")).fill()));
        log.info("Showcase demo: added {} sections", added);
    }
}
