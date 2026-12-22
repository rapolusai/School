package com.akshara.timetable;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.akshara.audit.AuditService;
import com.akshara.staff.LeaveService;
import com.akshara.staff.StaffLeaveApproved;
import com.akshara.staff.StaffLeaveCancelled;

/**
 * Approved leave marks a teacher away on the substitutions page for each school day of the leave, so their periods
 * are listed for substitutes at once; cancelling the leave removes those days again. Runs in the approving
 * transaction, so a rolled-back approval leaves nothing behind.
 */
@Component
class LeaveAbsences {

    private final SubstitutionService substitutions;
    private final LeaveService leave;
    private final AuditService audit;

    LeaveAbsences(SubstitutionService substitutions, LeaveService leave, AuditService audit) {
        this.substitutions = substitutions;
        this.leave = leave;
        this.audit = audit;
    }

    @EventListener
    void on(StaffLeaveApproved event) {
        String typeName = leave.types(true).stream().filter(t -> t.id().equals(event.leaveTypeId()))
                .map(t -> t.name()).findFirst().orElse(null);
        int marked = substitutions.recordLeave(event.userId(), event.workingDays(), typeName);
        if (marked > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("leaveRequest", event.requestId().toString());
            details.put("days", marked);
            audit.record("teacher_absence.from_leave", "teacher_absence", event.requestId(), details);
        }
    }

    @EventListener
    void on(StaffLeaveCancelled event) {
        int removed = substitutions.removeLeave(event.userId(), event.fromDate(), event.toDate());
        if (removed > 0) {
            audit.record("teacher_absence.leave_cancelled", "teacher_absence", event.requestId(),
                    Map.of("days", removed));
        }
    }
}
