package ma.ensasafi.medilink.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;
import ma.ensasafi.medilink.security.AuthenticatedUser;
import ma.ensasafi.medilink.service.SchedulingAndBookingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SchedulingAndBookingController {

    private final SchedulingAndBookingService schedulingService;

    public SchedulingAndBookingController(SchedulingAndBookingService schedulingService) {
        this.schedulingService = schedulingService;
    }

    @GetMapping("/appointments")
    public List<Map<String, Object>> listCalendar(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false) UUID clinicId,
            @RequestParam(required = false) UUID doctorId) {
        LocalDateTime effectiveFrom = from != null ? from : LocalDate.now().minusMonths(1).atStartOfDay();
        LocalDateTime effectiveTo = to != null ? to : LocalDate.now().plusMonths(3).atStartOfDay();
        return schedulingService.listAppointmentsForCalendar(actor, effectiveFrom, effectiveTo, clinicId, doctorId);
    }

    @PostMapping("/appointments")
    public ResponseEntity<Map<String, Object>> book(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody SchedulingAndBookingService.BookAppointmentRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(schedulingService.bookAppointment(actor, req, http.getRemoteAddr()));
    }

    @PatchMapping("/appointments/{id}/reschedule")
    public Map<String, Object> reschedule(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @Valid @RequestBody SchedulingAndBookingService.RescheduleRequest req,
            HttpServletRequest http) {
        return schedulingService.rescheduleAppointment(actor, id, req, http.getRemoteAddr());
    }

    @PostMapping("/appointments/{id}/cancel")
    public Map<String, Object> cancel(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @RequestBody(required = false) SchedulingAndBookingService.CancelRequest req,
            HttpServletRequest http) {
        return schedulingService.cancelAppointment(actor, id, req, http.getRemoteAddr());
    }

    @PatchMapping("/appointments/{id}/status")
    public Map<String, Object> updateStatus(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            @RequestParam AppointmentStatus status,
            HttpServletRequest http) {
        return schedulingService.updateAppointmentOperationalStatus(actor, id, status, http.getRemoteAddr());
    }

    @GetMapping("/doctors/{doctorId}/schedules")
    public List<Map<String, Object>> listSchedules(@PathVariable UUID doctorId) {
        return schedulingService.listDoctorSchedules(doctorId);
    }

    @PostMapping("/doctors/{doctorId}/schedules")
    public ResponseEntity<Map<String, Object>> addSchedule(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID doctorId,
            @Valid @RequestBody SchedulingAndBookingService.CreateScheduleRequest req,
            HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(schedulingService.addWorkingSchedule(actor, doctorId, req, http.getRemoteAddr()));
    }

    @PostMapping("/doctors/{doctorId}/exceptions")
    public ResponseEntity<Map<String, Object>> addException(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID doctorId,
            @Valid @RequestBody SchedulingAndBookingService.CreateExceptionRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(schedulingService.addScheduleException(actor, doctorId, req));
    }

    @GetMapping("/waitlist")
    public List<Map<String, Object>> listWaitlist(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(required = false) UUID clinicId) {
        return schedulingService.listWaitlist(actor, clinicId);
    }

    @PostMapping("/waitlist")
    public ResponseEntity<Map<String, Object>> joinWaitlist(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @Valid @RequestBody SchedulingAndBookingService.JoinWaitlistRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(schedulingService.joinWaitlist(actor, req));
    }

    @PostMapping("/waitlist/{id}/accept")
    public Map<String, Object> acceptWaitlistOffer(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable UUID id,
            HttpServletRequest http) {
        return schedulingService.acceptWaitlistOffer(actor, id, http.getRemoteAddr());
    }
}
