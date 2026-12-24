package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "medical_acts")
public class MedicalAct {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id")
    private DoctorProfile doctor;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 160)
    private String label;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "price_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal priceMad;

    @Column(name = "teleconsultation_compatible", nullable = false)
    private boolean teleconsultationCompatible = true;

    @Column(name = "insurance_convention_rate", nullable = false, precision = 5, scale = 2)
    private BigDecimal insuranceConventionRate = BigDecimal.ZERO;

    @Column(nullable = false)
    private boolean active = true;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Clinic getClinic() { return clinic; }
    public void setClinic(Clinic clinic) { this.clinic = clinic; }
    public DoctorProfile getDoctor() { return doctor; }
    public void setDoctor(DoctorProfile doctor) { this.doctor = doctor; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
    public BigDecimal getPriceMad() { return priceMad; }
    public void setPriceMad(BigDecimal priceMad) { this.priceMad = priceMad; }
    public boolean isTeleconsultationCompatible() { return teleconsultationCompatible; }
    public void setTeleconsultationCompatible(boolean teleconsultationCompatible) { this.teleconsultationCompatible = teleconsultationCompatible; }
    public BigDecimal getInsuranceConventionRate() { return insuranceConventionRate; }
    public void setInsuranceConventionRate(BigDecimal insuranceConventionRate) { this.insuranceConventionRate = insuranceConventionRate; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
