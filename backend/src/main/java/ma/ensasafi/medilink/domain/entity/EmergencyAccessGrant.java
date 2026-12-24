package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "emergency_access_grants")
public class EmergencyAccessGrant {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "patient_user_id", nullable = false)
    private UserAccount patient;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "doctor_user_id", nullable = false)
    private UserAccount doctorUser;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String justification;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt = Instant.now();

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "reviewed_by_admin", nullable = false)
    private boolean reviewedByAdmin = false;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UserAccount getPatient() { return patient; }
    public void setPatient(UserAccount patient) { this.patient = patient; }
    public UserAccount getDoctorUser() { return doctorUser; }
    public void setDoctorUser(UserAccount doctorUser) { this.doctorUser = doctorUser; }
    public Clinic getClinic() { return clinic; }
    public void setClinic(Clinic clinic) { this.clinic = clinic; }
    public String getJustification() { return justification; }
    public void setJustification(String justification) { this.justification = justification; }
    public Instant getGrantedAt() { return grantedAt; }
    public void setGrantedAt(Instant grantedAt) { this.grantedAt = grantedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public boolean isReviewedByAdmin() { return reviewedByAdmin; }
    public void setReviewedByAdmin(boolean reviewedByAdmin) { this.reviewedByAdmin = reviewedByAdmin; }
}
