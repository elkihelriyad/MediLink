package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "prescription_lines")
public class PrescriptionLine {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @Column(name = "line_order", nullable = false)
    private int lineOrder;

    @Column(name = "medication_name", nullable = false, length = 180)
    private String medicationName;

    @Column(name = "active_substance", length = 120)
    private String activeSubstance;

    @Column(nullable = false, length = 120)
    private String dosage;

    @Column(nullable = false, length = 220)
    private String posology;

    @Column(name = "administration_route", nullable = false, length = 60)
    private String administrationRoute = "Voie orale";

    @Column(name = "duration_days", nullable = false)
    private int durationDays;

    @Column(name = "specific_instructions", length = 255)
    private String specificInstructions;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Prescription getPrescription() { return prescription; }
    public void setPrescription(Prescription prescription) { this.prescription = prescription; }
    public int getLineOrder() { return lineOrder; }
    public void setLineOrder(int lineOrder) { this.lineOrder = lineOrder; }
    public String getMedicationName() { return medicationName; }
    public void setMedicationName(String medicationName) { this.medicationName = medicationName; }
    public String getActiveSubstance() { return activeSubstance; }
    public void setActiveSubstance(String activeSubstance) { this.activeSubstance = activeSubstance; }
    public String getDosage() { return dosage; }
    public void setDosage(String dosage) { this.dosage = dosage; }
    public String getPosology() { return posology; }
    public void setPosology(String posology) { this.posology = posology; }
    public String getAdministrationRoute() { return administrationRoute; }
    public void setAdministrationRoute(String administrationRoute) { this.administrationRoute = administrationRoute; }
    public int getDurationDays() { return durationDays; }
    public void setDurationDays(int durationDays) { this.durationDays = durationDays; }
    public String getSpecificInstructions() { return specificInstructions; }
    public void setSpecificInstructions(String specificInstructions) { this.specificInstructions = specificInstructions; }
}
