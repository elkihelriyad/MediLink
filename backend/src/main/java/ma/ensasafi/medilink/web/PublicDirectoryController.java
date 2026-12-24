package ma.ensasafi.medilink.web;

import ma.ensasafi.medilink.domain.enums.AppointmentMode;
import ma.ensasafi.medilink.domain.repository.MedicalActRepository;
import ma.ensasafi.medilink.service.SchedulingAndBookingService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public")
public class PublicDirectoryController {

    private final SchedulingAndBookingService schedulingService;
    private final MedicalActRepository medicalActRepository;

    public PublicDirectoryController(
            SchedulingAndBookingService schedulingService,
            MedicalActRepository medicalActRepository) {
        this.schedulingService = schedulingService;
        this.medicalActRepository = medicalActRepository;
    }

    @GetMapping("/clinics")
    public List<Map<String, Object>> listClinics() {
        return schedulingService.listActiveClinics();
    }

    @GetMapping("/doctors")
    public List<Map<String, Object>> searchDoctors(
            @RequestParam(required = false) String specialty,
            @RequestParam(required = false) UUID clinicId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Boolean videoOnly) {
        return schedulingService.searchDoctors(specialty, clinicId, city, videoOnly);
    }

    @GetMapping("/doctors/{doctorId}/slots")
    public List<Map<String, Object>> getSlots(
            @PathVariable UUID doctorId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID clinicId,
            @RequestParam(required = false) AppointmentMode mode) {
        return schedulingService.getDoctorDailySlots(doctorId, date, clinicId, mode);
    }

    @GetMapping("/clinics/{clinicId}/acts")
    public List<Map<String, Object>> listClinicActs(@PathVariable UUID clinicId) {
        return medicalActRepository.findByClinicIdAndActiveTrueOrderByLabelAsc(clinicId)
                .stream()
                .map(act -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", act.getId());
                    m.put("code", act.getCode());
                    m.put("label", act.getLabel());
                    m.put("durationMinutes", act.getDurationMinutes());
                    m.put("priceMad", act.getPriceMad());
                    m.put("teleconsultationCompatible", act.isTeleconsultationCompatible());
                    m.put("insuranceConventionRate", act.getInsuranceConventionRate());
                    return m;
                }).toList();
    }

    @PostMapping("/appointments/confirm-attendance/{token}")
    public Map<String, Object> confirmAttendance(@PathVariable String token) {
        return schedulingService.confirmAttendanceOneClick(token);
    }
}
