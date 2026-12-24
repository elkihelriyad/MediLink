package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "clinics")
public class Clinic {
    @Id
    private UUID id = UUID.randomUUID();

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(nullable = false, length = 80)
    private String city;

    @Column(nullable = false, length = 255)
    private String address;

    @Column(nullable = false, length = 40)
    private String phone;

    @Column(nullable = false, length = 180)
    private String email;

    @Column(nullable = false, length = 60)
    private String timezone = "Africa/Casablanca";

    @Column(name = "cancellation_cutoff_hours", nullable = false)
    private int cancellationCutoffHours = 24;

    @Column(name = "late_cancellation_fee_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal lateCancellationFeeMad = new BigDecimal("100.00");

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public int getCancellationCutoffHours() { return cancellationCutoffHours; }
    public void setCancellationCutoffHours(int cancellationCutoffHours) { this.cancellationCutoffHours = cancellationCutoffHours; }
    public BigDecimal getLateCancellationFeeMad() { return lateCancellationFeeMad; }
    public void setLateCancellationFeeMad(BigDecimal lateCancellationFeeMad) { this.lateCancellationFeeMad = lateCancellationFeeMad; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
