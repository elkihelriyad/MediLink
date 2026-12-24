package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.domain.enums.TeleconsultationStatus;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "teleconsultation_sessions")
public class TeleconsultationSession {
    @Id
    private UUID id = UUID.randomUUID();

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @Column(name = "room_code", nullable = false, unique = true, length = 64)
    private String roomCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TeleconsultationStatus status = TeleconsultationStatus.READY;

    @Column(name = "patient_waiting_since")
    private Instant patientWaitingSince;

    @Column(name = "doctor_joined_at")
    private Instant doctorJoinedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "duration_seconds", nullable = false)
    private long durationSeconds = 0;

    @Column(name = "audio_only_fallback_used", nullable = false)
    private boolean audioOnlyFallbackUsed = false;

    @Column(name = "guest_token_hash", length = 255)
    private String guestTokenHash;

    @Column(name = "guest_label", length = 100)
    private String guestLabel;

    @Column(name = "guest_consented_by_patient", nullable = false)
    private boolean guestConsentedByPatient = false;

    @Column(name = "guest_token_used", nullable = false)
    private boolean guestTokenUsed = false;

    @Column(name = "incident_notes", length = 500)
    private String incidentNotes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Appointment getAppointment() { return appointment; }
    public void setAppointment(Appointment appointment) { this.appointment = appointment; }
    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }
    public TeleconsultationStatus getStatus() { return status; }
    public void setStatus(TeleconsultationStatus status) { this.status = status; }
    public Instant getPatientWaitingSince() { return patientWaitingSince; }
    public void setPatientWaitingSince(Instant patientWaitingSince) { this.patientWaitingSince = patientWaitingSince; }
    public Instant getDoctorJoinedAt() { return doctorJoinedAt; }
    public void setDoctorJoinedAt(Instant doctorJoinedAt) { this.doctorJoinedAt = doctorJoinedAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
    public long getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(long durationSeconds) { this.durationSeconds = durationSeconds; }
    public boolean isAudioOnlyFallbackUsed() { return audioOnlyFallbackUsed; }
    public void setAudioOnlyFallbackUsed(boolean audioOnlyFallbackUsed) { this.audioOnlyFallbackUsed = audioOnlyFallbackUsed; }
    public String getGuestTokenHash() { return guestTokenHash; }
    public void setGuestTokenHash(String guestTokenHash) { this.guestTokenHash = guestTokenHash; }
    public String getGuestLabel() { return guestLabel; }
    public void setGuestLabel(String guestLabel) { this.guestLabel = guestLabel; }
    public boolean isGuestConsentedByPatient() { return guestConsentedByPatient; }
    public void setGuestConsentedByPatient(boolean guestConsentedByPatient) { this.guestConsentedByPatient = guestConsentedByPatient; }
    public boolean isGuestTokenUsed() { return guestTokenUsed; }
    public void setGuestTokenUsed(boolean guestTokenUsed) { this.guestTokenUsed = guestTokenUsed; }
    public String getIncidentNotes() { return incidentNotes; }
    public void setIncidentNotes(String incidentNotes) { this.incidentNotes = incidentNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
