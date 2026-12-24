package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.common.EncryptedStringConverter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "medical_records")
public class MedicalRecord {
    @Id
    private UUID id = UUID.randomUUID();

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "patient_user_id", nullable = false, unique = true)
    private UserAccount patient;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "origin_clinic_id")
    private Clinic originClinic;

    @Column(name = "blood_group", length = 10)
    private String bloodGroup;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "allergies_enc")
    private String allergies;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "chronic_conditions_enc")
    private String chronicConditions;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "surgical_history_enc")
    private String surgicalHistory;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "family_history_enc")
    private String familyHistory;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "ongoing_treatments_enc")
    private String ongoingTreatments;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "vaccines_enc")
    private String vaccines;

    @Column(name = "last_vitals_json", columnDefinition = "TEXT")
    private String lastVitalsJson;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UserAccount getPatient() { return patient; }
    public void setPatient(UserAccount patient) { this.patient = patient; }
    public Clinic getOriginClinic() { return originClinic; }
    public void setOriginClinic(Clinic originClinic) { this.originClinic = originClinic; }
    public String getBloodGroup() { return bloodGroup; }
    public void setBloodGroup(String bloodGroup) { this.bloodGroup = bloodGroup; }
    public String getAllergies() { return allergies; }
    public void setAllergies(String allergies) { this.allergies = allergies; }
    public String getChronicConditions() { return chronicConditions; }
    public void setChronicConditions(String chronicConditions) { this.chronicConditions = chronicConditions; }
    public String getSurgicalHistory() { return surgicalHistory; }
    public void setSurgicalHistory(String surgicalHistory) { this.surgicalHistory = surgicalHistory; }
    public String getFamilyHistory() { return familyHistory; }
    public void setFamilyHistory(String familyHistory) { this.familyHistory = familyHistory; }
    public String getOngoingTreatments() { return ongoingTreatments; }
    public void setOngoingTreatments(String ongoingTreatments) { this.ongoingTreatments = ongoingTreatments; }
    public String getVaccines() { return vaccines; }
    public void setVaccines(String vaccines) { this.vaccines = vaccines; }
    public String getLastVitalsJson() { return lastVitalsJson; }
    public void setLastVitalsJson(String lastVitalsJson) { this.lastVitalsJson = lastVitalsJson; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
