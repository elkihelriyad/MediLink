package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.common.EncryptedStringConverter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "consultation_notes")
public class ConsultationNote {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "medical_record_id", nullable = false)
    private MedicalRecord medicalRecord;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "doctor_id", nullable = false)
    private DoctorProfile doctor;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "chief_complaint_enc", nullable = false)
    private String chiefComplaint;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "clinical_observations_enc", nullable = false)
    private String clinicalObservations;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "diagnosis_enc")
    private String diagnosis;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "treatment_plan_enc")
    private String treatmentPlan;

    @Column(name = "vitals_json", columnDefinition = "TEXT")
    private String vitalsJson;

    @Column(name = "signed_by_doctor", nullable = false)
    private boolean signedByDoctor = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public MedicalRecord getMedicalRecord() { return medicalRecord; }
    public void setMedicalRecord(MedicalRecord medicalRecord) { this.medicalRecord = medicalRecord; }
    public Appointment getAppointment() { return appointment; }
    public void setAppointment(Appointment appointment) { this.appointment = appointment; }
    public DoctorProfile getDoctor() { return doctor; }
    public void setDoctor(DoctorProfile doctor) { this.doctor = doctor; }
    public Clinic getClinic() { return clinic; }
    public void setClinic(Clinic clinic) { this.clinic = clinic; }
    public String getChiefComplaint() { return chiefComplaint; }
    public void setChiefComplaint(String chiefComplaint) { this.chiefComplaint = chiefComplaint; }
    public String getClinicalObservations() { return clinicalObservations; }
    public void setClinicalObservations(String clinicalObservations) { this.clinicalObservations = clinicalObservations; }
    public String getDiagnosis() { return diagnosis; }
    public void setDiagnosis(String diagnosis) { this.diagnosis = diagnosis; }
    public String getTreatmentPlan() { return treatmentPlan; }
    public void setTreatmentPlan(String treatmentPlan) { this.treatmentPlan = treatmentPlan; }
    public String getVitalsJson() { return vitalsJson; }
    public void setVitalsJson(String vitalsJson) { this.vitalsJson = vitalsJson; }
    public boolean isSignedByDoctor() { return signedByDoctor; }
    public void setSignedByDoctor(boolean signedByDoctor) { this.signedByDoctor = signedByDoctor; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
