package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.common.EncryptedStringConverter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "dependent_profiles")
public class DependentProfile {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guardian_user_id", nullable = false)
    private UserAccount guardian;

    @Column(name = "first_name", nullable = false, length = 100)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 100)
    private String lastName;

    @Column(name = "birth_date", nullable = false)
    private LocalDate birthDate;

    @Column(length = 20)
    private String gender;

    @Column(nullable = false, length = 40)
    private String relationship;

    @Column(name = "delegated_to_email", length = 180)
    private String delegatedToEmail;

    @Column(name = "delegation_active", nullable = false)
    private boolean delegationActive = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "emancipated_user_id")
    private UserAccount emancipatedUser;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "allergies_enc")
    private String allergies;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "notes_enc")
    private String notes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public String getFullName() { return firstName + " " + lastName; }
    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UserAccount getGuardian() { return guardian; }
    public void setGuardian(UserAccount guardian) { this.guardian = guardian; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate birthDate) { this.birthDate = birthDate; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getRelationship() { return relationship; }
    public void setRelationship(String relationship) { this.relationship = relationship; }
    public String getDelegatedToEmail() { return delegatedToEmail; }
    public void setDelegatedToEmail(String delegatedToEmail) { this.delegatedToEmail = delegatedToEmail; }
    public boolean isDelegationActive() { return delegationActive; }
    public void setDelegationActive(boolean delegationActive) { this.delegationActive = delegationActive; }
    public UserAccount getEmancipatedUser() { return emancipatedUser; }
    public void setEmancipatedUser(UserAccount emancipatedUser) { this.emancipatedUser = emancipatedUser; }
    public String getAllergies() { return allergies; }
    public void setAllergies(String allergies) { this.allergies = allergies; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
