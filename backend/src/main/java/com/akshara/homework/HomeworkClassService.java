package com.akshara.homework;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.akshara.audit.AuditService;
import com.akshara.audit.AuditService.Actor;
import com.akshara.files.FileStore;
import com.akshara.files.IncomingFile;
import com.akshara.files.StoredFileInfo;
import com.akshara.homework.HomeworkViews.Tracker;
import com.akshara.shared.ApiException;
import com.akshara.shared.TenantContext;

/**
 * Homework for students without a phone or computer: the teacher ticks notebook work in class (handed in, needs
 * redo, not done), photographs a notebook for the record, and gives one student a later due date. Parents of a
 * student marked "not done" are told when the school has homework messages on.
 */
@Service
@Transactional
public class HomeworkClassService {

    /** What a teacher marks for one student. CLEAR removes a mark made in class. */
    public enum Mark {
        HANDED_IN, NEEDS_REDO, NOT_DONE, CLEAR
    }

    public record ClassMark(UUID studentId, Mark mark, String remark) {
    }

    static final int MAX_MARKS = 300;

    private final HomeworkService homework;
    private final SubmissionRepository submissions;
    private final ExtensionRepository extensions;
    private final FileStore files;
    private final HomeworkReminders reminders;
    private final AuditService audit;

    HomeworkClassService(HomeworkService homework, SubmissionRepository submissions, ExtensionRepository extensions,
            FileStore files, HomeworkReminders reminders, AuditService audit) {
        this.homework = homework;
        this.submissions = submissions;
        this.extensions = extensions;
        this.files = files;
        this.reminders = reminders;
        this.audit = audit;
    }

    /** Records the teacher's marks for any number of students of the homework, then returns the tracker. */
    public Tracker mark(HomeworkScope scope, UUID homeworkId, List<ClassMark> marks, Actor by, Instant at) {
        TenantContext.require();
        if (marks == null || marks.isEmpty()) {
            throw ApiException.badRequest("Mark at least one student.", "marks");
        }
        if (marks.size() > MAX_MARKS) {
            throw ApiException.badRequest("Mark at most " + MAX_MARKS + " students at a time.", "marks");
        }
        LocalDate today = LocalDate.ofInstant(at, HomeworkService.INDIA);
        int handedIn = 0;
        int notDone = 0;
        int redo = 0;
        int cleared = 0;
        String title = null;
        for (ClassMark m : marks) {
            if (m == null || m.studentId() == null || m.mark() == null) {
                throw ApiException.badRequest("Pick a student and a mark.", "marks");
            }
            HomeworkService.OnHomework on = homework.studentOn(scope, homeworkId, m.studentId());
            title = on.homework().getTitle();
            String remark = remark(m.remark());
            Submission sub = submissions.findByHomeworkIdAndStudentId(homeworkId, m.studentId()).orElse(null);
            if (m.mark() == Mark.CLEAR) {
                if (sub != null && Submission.CLASS.equals(sub.getHandedIn())) {
                    for (StoredFileInfo f : files.list(HomeworkService.submissionFiles(sub.getId()))) {
                        files.delete(HomeworkService.submissionFiles(sub.getId()), f.id());
                    }
                    submissions.delete(sub);
                    submissions.flush();
                    cleared++;
                }
                continue;
            }
            LocalDate dueOn = homework.dueFor(on.homework(), m.studentId());
            boolean late = today.isAfter(dueOn);
            SubmissionStatus status = switch (m.mark()) {
                case HANDED_IN -> SubmissionStatus.REVIEWED;
                case NEEDS_REDO -> SubmissionStatus.NEEDS_REDO;
                default -> SubmissionStatus.NOT_DONE;
            };
            boolean wasNotDone = sub != null && sub.getStatus() == SubmissionStatus.NOT_DONE;
            if (sub == null) {
                sub = Submission.inClass(homeworkId, m.studentId(), late, by, at);
            }
            sub.markInClass(status, late, remark, by, at);
            submissions.saveAndFlush(sub);
            switch (m.mark()) {
                case HANDED_IN -> handedIn++;
                case NEEDS_REDO -> redo++;
                default -> {
                    notDone++;
                    if (!wasNotDone) {
                        reminders.onNotDone(on.homework(), on.section(), on.student(), dueOn, at);
                    }
                }
            }
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("homework", title);
        details.put("handedIn", handedIn);
        details.put("needsRedo", redo);
        details.put("notDone", notDone);
        details.put("cleared", cleared);
        audit.record(by, "homework.marked_in_class", "homework", homeworkId, details);
        return homework.tracker(scope, homeworkId, today);
    }

    /** The teacher photographs a student's notebook: the photos are kept with the student's (in-class) work. */
    public Tracker photos(HomeworkScope scope, UUID homeworkId, UUID studentId, List<IncomingFile> photos, Actor by,
            Instant at) {
        TenantContext.require();
        if (photos == null || photos.isEmpty()) {
            throw ApiException.badRequest("Add a photo.", "files");
        }
        HomeworkService.OnHomework on = homework.studentOn(scope, homeworkId, studentId);
        LocalDate today = LocalDate.ofInstant(at, HomeworkService.INDIA);
        Submission sub = submissions.findByHomeworkIdAndStudentId(homeworkId, studentId).orElse(null);
        if (sub == null) {
            boolean late = today.isAfter(homework.dueFor(on.homework(), studentId));
            sub = Submission.inClass(homeworkId, studentId, late, by, at);
            sub.markInClass(SubmissionStatus.REVIEWED, late, null, by, at);
            sub = submissions.saveAndFlush(sub);
        }
        int existing = files.list(HomeworkService.submissionFiles(sub.getId())).size();
        if (existing + photos.size() > StudentHomeworkService.MAX_FILES) {
            throw ApiException.badRequest("Keep at most " + StudentHomeworkService.MAX_FILES + " files per student.",
                    "files");
        }
        for (IncomingFile f : photos) {
            files.put(HomeworkService.submissionFiles(sub.getId()), f, by.id());
        }
        audit.record(by, "homework.photo_added", "submission", sub.getId(),
                Map.of("homework", on.homework().getTitle(), "student", on.student().fullName(), "files",
                        photos.size()));
        return homework.tracker(scope, homeworkId, today);
    }

    /** A later due date for one student (absent, ill, ...). It cannot be before the homework's own due date. */
    public Tracker extend(HomeworkScope scope, UUID homeworkId, UUID studentId, LocalDate dueOn, String reason,
            Actor by, Instant at) {
        TenantContext.require();
        HomeworkService.OnHomework on = homework.studentOn(scope, homeworkId, studentId);
        if (dueOn == null || !dueOn.isAfter(on.homework().getDueOn())) {
            throw ApiException.badRequest("Pick a date after the homework's due date.", "dueOn");
        }
        if (dueOn.isAfter(on.homework().getDueOn().plusDays(90))) {
            throw ApiException.badRequest("Pick a date within 90 days of the due date.", "dueOn");
        }
        String why = remark(reason);
        if (why != null && why.length() > 200) {
            throw ApiException.badRequest("Keep the reason to 200 characters.", "reason");
        }
        Extension ext = extensions.findByHomeworkIdAndStudentId(homeworkId, studentId)
                .orElseGet(() -> new Extension(homeworkId, studentId));
        ext.set(dueOn, why, by.name());
        extensions.saveAndFlush(ext);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("homework", on.homework().getTitle());
        details.put("student", on.student().fullName());
        details.put("dueOn", dueOn.toString());
        audit.record(by, "homework.extended", "homework", homeworkId, details);
        return homework.tracker(scope, homeworkId, LocalDate.ofInstant(at, HomeworkService.INDIA));
    }

    public Tracker clearExtension(HomeworkScope scope, UUID homeworkId, UUID studentId, Actor by, Instant at) {
        TenantContext.require();
        HomeworkService.OnHomework on = homework.studentOn(scope, homeworkId, studentId);
        extensions.findByHomeworkIdAndStudentId(homeworkId, studentId).ifPresent(e -> {
            extensions.delete(e);
            extensions.flush();
            audit.record(by, "homework.extension_removed", "homework", homeworkId,
                    Map.of("homework", on.homework().getTitle(), "student", on.student().fullName()));
        });
        return homework.tracker(scope, homeworkId, LocalDate.ofInstant(at, HomeworkService.INDIA));
    }

    private static String remark(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.replaceAll("\\p{Cntrl}+", " ").strip();
        if (clean.length() > 500) {
            throw ApiException.badRequest("Keep the remark to 500 characters.", "remark");
        }
        return clean.isEmpty() ? null : clean;
    }
}
