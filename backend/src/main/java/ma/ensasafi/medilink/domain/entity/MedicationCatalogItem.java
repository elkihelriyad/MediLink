package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "medication_catalog")
public class MedicationCatalogItem {
    @Id
    private UUID id = UUID.randomUUID();

    @Column(name = "cis_code", nullable = false, unique = true, length = 30)
    private String cisCode;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(name = "active_substance", nullable = false, length = 120)
    private String activeSubstance;

    @Column(name = "allergen_family", length = 80)
    private String allergenFamily;

    @Column(name = "form_and_dosage", nullable = false, length = 120)
    private String formAndDosage;

    @Column(name = "default_posology", length = 200)
    private String defaultPosology;

    @Column(name = "interaction_substances", length = 255)
    private String interactionSubstances;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getCisCode() { return cisCode; }
    public void setCisCode(String cisCode) { this.cisCode = cisCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getActiveSubstance() { return activeSubstance; }
    public void setActiveSubstance(String activeSubstance) { this.activeSubstance = activeSubstance; }
    public String getAllergenFamily() { return allergenFamily; }
    public void setAllergenFamily(String allergenFamily) { this.allergenFamily = allergenFamily; }
    public String getFormAndDosage() { return formAndDosage; }
    public void setFormAndDosage(String formAndDosage) { this.formAndDosage = formAndDosage; }
    public String getDefaultPosology() { return defaultPosology; }
    public void setDefaultPosology(String defaultPosology) { this.defaultPosology = defaultPosology; }
    public String getInteractionSubstances() { return interactionSubstances; }
    public void setInteractionSubstances(String interactionSubstances) { this.interactionSubstances = interactionSubstances; }
}
