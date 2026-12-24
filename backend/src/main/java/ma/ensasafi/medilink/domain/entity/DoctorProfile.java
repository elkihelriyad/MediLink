package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "doctors")
public class DoctorProfile {
    @Id
    private UUID id = UUID.randomUUID();

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserAccount user;

    @Column(name = "license_number", nullable = false, unique = true, length = 60)
    private String licenseNumber;

    @Column(name = "specialty_code", nullable = false, length = 40)
    private String specialtyCode;

    @Column(name = "specialty_name", nullable = false, length = 120)
    private String specialtyName;

    @Column(columnDefinition = "TEXT")
    private String biography;

    @Column(name = "consultation_fee_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal consultationFeeMad;

    @Column(name = "teleconsultation_fee_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal teleconsultationFeeMad;

    @Column(name = "teleconsultation_enabled", nullable = false)
    private boolean teleconsultationEnabled = true;

    @Column(name = "accepting_new_patients", nullable = false)
    private boolean acceptingNewPatients = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UserAccount getUser() { return user; }
    public void setUser(UserAccount user) { this.user = user; }
    public String getLicenseNumber() { return licenseNumber; }
    public void setLicenseNumber(String licenseNumber) { this.licenseNumber = licenseNumber; }
    public String getSpecialtyCode() { return specialtyCode; }
    public void setSpecialtyCode(String specialtyCode) { this.specialtyCode = specialtyCode; }
    public String getSpecialtyName() { return specialtyName; }
    public void setSpecialtyName(String specialtyName) { this.specialtyName = specialtyName; }
    public String getBiography() { return biography; }
    public void setBiography(String biography) { this.biography = biography; }
    public BigDecimal getConsultationFeeMad() { return consultationFeeMad; }
    public void setConsultationFeeMad(BigDecimal consultationFeeMad) { this.consultationFeeMad = consultationFeeMad; }
    public BigDecimal getTeleconsultationFeeMad() { return teleconsultationFeeMad; }
    public void setTeleconsultationFeeMad(BigDecimal teleconsultationFeeMad) { this.teleconsultationFeeMad = teleconsultationFeeMad; }
    public boolean isTeleconsultationEnabled() { return teleconsultationEnabled; }
    public void setTeleconsultationEnabled(boolean teleconsultationEnabled) { this.teleconsultationEnabled = teleconsultationEnabled; }
    public boolean isAcceptingNewPatients() { return acceptingNewPatients; }
    public void setAcceptingNewPatients(boolean acceptingNewPatients) { this.acceptingNewPatients = acceptingNewPatients; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
