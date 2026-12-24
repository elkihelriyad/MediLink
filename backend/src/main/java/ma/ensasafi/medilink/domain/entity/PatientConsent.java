package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "patient_consents")
public class PatientConsent {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_user_id", nullable = false)
    private UserAccount patient;

    @Column(name = "consent_type", nullable = false, length = 50)
    private String consentType;

    @Column(name = "policy_version", nullable = false, length = 20)
    private String policyVersion;

    @Column(nullable = false)
    private boolean granted;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "target_clinic_id")
    private Clinic targetClinic;

    @Column(name = "masked_sections", length = 255)
    private String maskedSections;

    @Column(name = "ip_address", length = 64)
    private String ipAddress;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UserAccount getPatient() { return patient; }
    public void setPatient(UserAccount patient) { this.patient = patient; }
    public String getConsentType() { return consentType; }
    public void setConsentType(String consentType) { this.consentType = consentType; }
    public String getPolicyVersion() { return policyVersion; }
    public void setPolicyVersion(String policyVersion) { this.policyVersion = policyVersion; }
    public boolean isGranted() { return granted; }
    public void setGranted(boolean granted) { this.granted = granted; }
    public Clinic getTargetClinic() { return targetClinic; }
    public void setTargetClinic(Clinic targetClinic) { this.targetClinic = targetClinic; }
    public String getMaskedSections() { return maskedSections; }
    public void setMaskedSections(String maskedSections) { this.maskedSections = maskedSections; }
    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }
    public Instant getRecordedAt() { return recordedAt; }
    public void setRecordedAt(Instant recordedAt) { this.recordedAt = recordedAt; }
}
