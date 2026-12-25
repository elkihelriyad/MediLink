package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.domain.enums.AppointmentMode;
import ma.ensasafi.medilink.domain.enums.AppointmentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "appointments")
public class Appointment {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "doctor_id", nullable = false)
    private DoctorProfile doctor;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "patient_user_id", nullable = false)
    private UserAccount patient;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "dependent_id")
    private DependentProfile dependent;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "medical_act_id")
    private MedicalAct medicalAct;

    @Column(name = "additional_act_label", length = 160)
    private String additionalActLabel;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Column(name = "timezone_id", nullable = false, length = 60)
    private String timezoneId = "Africa/Casablanca";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AppointmentMode mode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AppointmentStatus status;

    @Column(name = "lock_expires_at")
    private Instant lockExpiresAt;

    @Column(name = "fee_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal feeMad;

    @Column(name = "cancellation_fee_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal cancellationFeeMad = BigDecimal.ZERO;

    @Column(name = "insurance_declared", length = 80)
    private String insuranceDeclared;

    @Column(name = "patient_confirmed_attendance", nullable = false)
    private boolean patientConfirmedAttendance = false;

    @Column(name = "attendance_confirm_token", length = 80)
    private String attendanceConfirmToken;

    @Column(name = "schedule_version", nullable = false)
    private int scheduleVersion = 1;

    @Column(name = "recurring_series_id")
    private UUID recurringSeriesId;

    @Column(length = 300)
    private String reason;

    @Column(name = "cancellation_reason", length = 300)
    private String cancellationReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private UserAccount createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public DoctorProfile getDoctor() { return doctor; }
    public void setDoctor(DoctorProfile doctor) { this.doctor = doctor; }
    public Clinic getClinic() { return clinic; }
    public void setClinic(Clinic clinic) { this.clinic = clinic; }
    public UserAccount getPatient() { return patient; }
    public void setPatient(UserAccount patient) { this.patient = patient; }
    public DependentProfile getDependent() { return dependent; }
    public void setDependent(DependentProfile dependent) { this.dependent = dependent; }
    public MedicalAct getMedicalAct() { return medicalAct; }
    public void setMedicalAct(MedicalAct medicalAct) { this.medicalAct = medicalAct; }
    public String getAdditionalActLabel() { return additionalActLabel; }
    public void setAdditionalActLabel(String additionalActLabel) { this.additionalActLabel = additionalActLabel; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public String getTimezoneId() { return timezoneId; }
    public void setTimezoneId(String timezoneId) { this.timezoneId = timezoneId; }
    public AppointmentMode getMode() { return mode; }
    public void setMode(AppointmentMode mode) { this.mode = mode; }
    public AppointmentStatus getStatus() { return status; }
    public void setStatus(AppointmentStatus status) { this.status = status; }
    public Instant getLockExpiresAt() { return lockExpiresAt; }
    public void setLockExpiresAt(Instant lockExpiresAt) { this.lockExpiresAt = lockExpiresAt; }
    public BigDecimal getFeeMad() { return feeMad; }
    public void setFeeMad(BigDecimal feeMad) { this.feeMad = feeMad; }
    public BigDecimal getCancellationFeeMad() { return cancellationFeeMad; }
    public void setCancellationFeeMad(BigDecimal cancellationFeeMad) { this.cancellationFeeMad = cancellationFeeMad; }
    public String getInsuranceDeclared() { return insuranceDeclared; }
    public void setInsuranceDeclared(String insuranceDeclared) { this.insuranceDeclared = insuranceDeclared; }
    public boolean isPatientConfirmedAttendance() { return patientConfirmedAttendance; }
    public void setPatientConfirmedAttendance(boolean patientConfirmedAttendance) { this.patientConfirmedAttendance = patientConfirmedAttendance; }
    public String getAttendanceConfirmToken() { return attendanceConfirmToken; }
    public void setAttendanceConfirmToken(String attendanceConfirmToken) { this.attendanceConfirmToken = attendanceConfirmToken; }
    public int getScheduleVersion() { return scheduleVersion; }
    public void setScheduleVersion(int scheduleVersion) { this.scheduleVersion = scheduleVersion; }
    public UUID getRecurringSeriesId() { return recurringSeriesId; }
    public void setRecurringSeriesId(UUID recurringSeriesId) { this.recurringSeriesId = recurringSeriesId; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getCancellationReason() { return cancellationReason; }
    public void setCancellationReason(String cancellationReason) { this.cancellationReason = cancellationReason; }
    public UserAccount getCreatedBy() { return createdBy; }
    public void setCreatedBy(UserAccount createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
