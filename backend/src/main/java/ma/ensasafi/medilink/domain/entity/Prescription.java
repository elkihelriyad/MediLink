package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.common.EncryptedStringConverter;
import ma.ensasafi.medilink.domain.enums.PrescriptionStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "prescriptions")
public class Prescription {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "patient_user_id", nullable = false)
    private UserAccount patient;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "dependent_id")
    private DependentProfile dependent;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "doctor_id", nullable = false)
    private DoctorProfile doctor;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consultation_note_id")
    private ConsultationNote consultationNote;

    @Column(name = "version_number", nullable = false)
    private int versionNumber = 1;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_version_id")
    private Prescription previousVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PrescriptionStatus status = PrescriptionStatus.DRAFT;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "general_instructions_enc")
    private String generalInstructions;

    @Column(name = "allergy_override_reason", length = 300)
    private String allergyOverrideReason;

    @Column(name = "signature_hash", length = 128)
    private String signatureHash;

    @Column(name = "verification_code", unique = true, length = 40)
    private String verificationCode;

    @Column(name = "signed_at")
    private Instant signedAt;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "prescription", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("lineOrder ASC")
    private List<PrescriptionLine> lines = new ArrayList<>();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UserAccount getPatient() { return patient; }
    public void setPatient(UserAccount patient) { this.patient = patient; }
    public DependentProfile getDependent() { return dependent; }
    public void setDependent(DependentProfile dependent) { this.dependent = dependent; }
    public DoctorProfile getDoctor() { return doctor; }
    public void setDoctor(DoctorProfile doctor) { this.doctor = doctor; }
    public Clinic getClinic() { return clinic; }
    public void setClinic(Clinic clinic) { this.clinic = clinic; }
    public Appointment getAppointment() { return appointment; }
    public void setAppointment(Appointment appointment) { this.appointment = appointment; }
    public ConsultationNote getConsultationNote() { return consultationNote; }
    public void setConsultationNote(ConsultationNote consultationNote) { this.consultationNote = consultationNote; }
    public int getVersionNumber() { return versionNumber; }
    public void setVersionNumber(int versionNumber) { this.versionNumber = versionNumber; }
    public Prescription getPreviousVersion() { return previousVersion; }
    public void setPreviousVersion(Prescription previousVersion) { this.previousVersion = previousVersion; }
    public PrescriptionStatus getStatus() { return status; }
    public void setStatus(PrescriptionStatus status) { this.status = status; }
    public String getGeneralInstructions() { return generalInstructions; }
    public void setGeneralInstructions(String generalInstructions) { this.generalInstructions = generalInstructions; }
    public String getAllergyOverrideReason() { return allergyOverrideReason; }
    public void setAllergyOverrideReason(String allergyOverrideReason) { this.allergyOverrideReason = allergyOverrideReason; }
    public String getSignatureHash() { return signatureHash; }
    public void setSignatureHash(String signatureHash) { this.signatureHash = signatureHash; }
    public String getVerificationCode() { return verificationCode; }
    public void setVerificationCode(String verificationCode) { this.verificationCode = verificationCode; }
    public Instant getSignedAt() { return signedAt; }
    public void setSignedAt(Instant signedAt) { this.signedAt = signedAt; }
    public LocalDate getValidUntil() { return validUntil; }
    public void setValidUntil(LocalDate validUntil) { this.validUntil = validUntil; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public List<PrescriptionLine> getLines() { return lines; }
    public void setLines(List<PrescriptionLine> lines) { this.lines = lines; }
}
