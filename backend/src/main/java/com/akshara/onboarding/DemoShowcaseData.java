package com.akshara.onboarding;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.akshara.academics.AcademicsService;
import com.akshara.academics.AcademicsService.ClassView;
import com.akshara.academics.AcademicsService.SectionView;
import com.akshara.academics.AcademicsService.TeacherRef;
import com.akshara.audit.AuditService.Actor;
import com.akshara.staff.EmploymentType;
import com.akshara.staff.StaffForms.CreateStaff;
import com.akshara.staff.StaffService;
import com.akshara.students.Gender;
import com.akshara.students.GuardianRelation;
import com.akshara.students.StudentForms;
import com.akshara.students.StudentForms.GuardianFields;
import com.akshara.students.StudentService;

/**
 * Extra demo data for the shareable showcase school (akshara.demo.showcase): every class gets at least two sections,
 * each new section a few students, and every section without a class teacher gets one: a demo teacher who is not yet
 * a class teacher, or a new teacher (with a sign-in, the demo password) when there are none left. Safe to run again: classes that already have two sections and sections that already have
 * a class teacher are left as they are.
 */
final class DemoShowcaseData {

    static final int STUDENTS_PER_NEW_SECTION = 6;

    private static final List<String> BOYS = List.of("Aditya", "Rohan", "Siddharth", "Nikhil", "Pranav", "Harsha",
            "Manish", "Tarun", "Dev", "Yash", "Akhil", "Rithvik");
    private static final List<String> GIRLS = List.of("Sneha", "Pooja", "Divya", "Keerthi", "Harini", "Bhavya",
            "Swathi", "Meghana", "Ananya", "Riya", "Lavanya", "Shreya");
    private static final List<String> SURNAMES = List.of("Reddy", "Rao", "Naidu", "Sharma", "Varma", "Patel",
            "Iyer", "Chowdary", "Kumar", "Goud", "Menon", "Pillai");

    /** name|mailbox|subject: teachers added so that every section has a class teacher. */
    static final List<String> NEW_TEACHERS = List.of("Venkat Reddy|venkat.reddy|Mathematics",
            "Shalini Rao|shalini.rao|English", "Mahesh Babu|mahesh.babu|Science", "Padma Priya|padma.priya|Telugu",
            "Naveen Kumar|naveen.kumar|Social Studies", "Rekha Sharma|rekha.sharma|Hindi",
            "Gopal Krishna|gopal.krishna|Computer Science", "Usha Rani|usha.rani|Mathematics",
            "Prasad Varma|prasad.varma|Science", "Jyothi Lakshmi|jyothi.lakshmi|English",
            "Anil Chowdary|anil.chowdary|Physical Education", "Sravani Devi|sravani.devi|Art and Craft");

    private final AcademicsService academics;
    private final StudentService students;
    private final StaffService staff;
    private final String passwordHash;
    private final Actor actor;

    DemoShowcaseData(AcademicsService academics, StudentService students, StaffService staff, String passwordHash,
            Actor actor) {
        this.academics = academics;
        this.students = students;
        this.staff = staff;
        this.passwordHash = passwordHash;
        this.actor = actor;
    }

    /** Returns the number of sections added. */
    int fill() {
        int added = 0;
        int next = 0;
        for (ClassView schoolClass : academics.classes()) {
            if (schoolClass.sections().size() >= 2) {
                continue;
            }
            Set<String> taken = new HashSet<>();
            schoolClass.sections().forEach(s -> taken.add(s.name()));
            String letter = taken.contains("B") ? "C" : "B";
            SectionView section = academics.createSection(schoolClass.id(), letter, 40, null, actor);
            int level = DemoSchoolData.level(schoolClass.name());
            for (int roll = 1; roll <= STUDENTS_PER_NEW_SECTION; roll++, next++) {
                admit(next, level, section.id(), roll);
            }
            added++;
        }
        assignClassTeachers();
        return added;
    }

    private void admit(int index, int level, UUID sectionId, int roll) {
        boolean girl = index % 2 == 1;
        String first = (girl ? GIRLS : BOYS).get((index / 2) % 12);
        String last = SURNAMES.get((index * 5) % SURNAMES.size());
        LocalDate dateOfBirth = LocalDate.of(2026 - 5 - level, 1 + (index * 5) % 12, 1 + (index * 7) % 28);
        String parent = (girl ? "Lakshmi " : "Ramesh ") + last;
        GuardianFields guardian = new GuardianFields(parent, girl ? GuardianRelation.MOTHER : GuardianRelation.FATHER,
                "98767" + String.format("%05d", 1 + index), null, null, true);
        students.create(new StudentForms.CreateStudent("DEMO/2026/" + String.format("%03d", index + 1), first, last,
                dateOfBirth, girl ? Gender.FEMALE : Gender.MALE, LocalDate.of(2026, 6, 1), null, null, null, null,
                sectionId, roll, List.of(guardian)), actor);
    }

    private void assignClassTeachers() {
        Set<UUID> busy = new HashSet<>();
        List<SectionView> open = new java.util.ArrayList<>();
        for (ClassView schoolClass : academics.classes()) {
            for (SectionView s : schoolClass.sections()) {
                if (s.classTeacher() != null) {
                    busy.add(s.classTeacher().id());
                } else {
                    open.add(s);
                }
            }
        }
        List<TeacherRef> free = new java.util.ArrayList<>(
                academics.teachers().stream().filter(t -> !busy.contains(t.id())).toList());
        Set<String> names = new HashSet<>();
        academics.teachers().forEach(t -> names.add(t.name()));
        for (int n = 0; free.size() < open.size() && n < NEW_TEACHERS.size(); n++) {
            String[] t = NEW_TEACHERS.get(n).split("\\|");
            if (names.contains(t[0])) {
                continue;
            }
            UUID id = staff.create(new CreateStaff(t[0], t[1] + DemoDataSeeder.DEMO_DOMAIN, null, List.of("TEACHER"),
                    "AKS-" + (801 + n), "Trained Graduate Teacher (TGT) - " + t[2], null, EmploymentType.PERMANENT,
                    LocalDate.of(2023, 6, 1), "98480104" + String.format("%02d", n + 1), "B.Ed.", null, null),
                    passwordHash, actor).userId();
            free.add(new TeacherRef(id, t[0]));
        }
        for (int i = 0; i < open.size() && i < free.size(); i++) {
            SectionView s = open.get(i);
            academics.updateSection(s.id(), s.name(), s.capacity(), free.get(i).id());
        }
    }
}
