package ma.ensasafi.medilink.domain.entity;

import jakarta.persistence.*;
import ma.ensasafi.medilink.domain.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction {
    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "patient_user_id", nullable = false)
    private UserAccount patient;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "clinic_id", nullable = false)
    private Clinic clinic;

    @Column(name = "amount_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal amountMad;

    @Column(name = "gross_amount_mad", precision = 10, scale = 2)
    private BigDecimal grossAmountMad;

    @Column(name = "discount_amount_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal discountAmountMad = BigDecimal.ZERO;

    @Column(name = "provider_session_ref", length = 120)
    private String providerSessionRef;

    @Column(name = "late_payment_refund_required", nullable = false)
    private boolean latePaymentRefundRequired = false;

    @Column(name = "refunded_amount_mad", nullable = false, precision = 10, scale = 2)
    private BigDecimal refundedAmountMad = BigDecimal.ZERO;

    @Column(nullable = false, length = 10)
    private String currency = "MAD";

    @Column(name = "payment_method", nullable = false, length = 40)
    private String paymentMethod = "SIMULATED_CARD";

    @Column(name = "simulation_scenario", length = 40)
    private String simulationScenario;

    @Column(name = "card_last4_masked", length = 4)
    private String cardLast4Masked;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentStatus status;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Column(name = "invoice_number", unique = true, length = 50)
    private String invoiceNumber;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Appointment getAppointment() { return appointment; }
    public void setAppointment(Appointment appointment) { this.appointment = appointment; }
    public UserAccount getPatient() { return patient; }
    public void setPatient(UserAccount patient) { this.patient = patient; }
    public Clinic getClinic() { return clinic; }
    public void setClinic(Clinic clinic) { this.clinic = clinic; }
    public BigDecimal getAmountMad() { return amountMad; }
    public void setAmountMad(BigDecimal amountMad) { this.amountMad = amountMad; }
    public BigDecimal getGrossAmountMad() { return grossAmountMad; }
    public void setGrossAmountMad(BigDecimal grossAmountMad) { this.grossAmountMad = grossAmountMad; }
    public BigDecimal getDiscountAmountMad() { return discountAmountMad; }
    public void setDiscountAmountMad(BigDecimal discountAmountMad) { this.discountAmountMad = discountAmountMad; }
    public String getProviderSessionRef() { return providerSessionRef; }
    public void setProviderSessionRef(String providerSessionRef) { this.providerSessionRef = providerSessionRef; }
    public boolean isLatePaymentRefundRequired() { return latePaymentRefundRequired; }
    public void setLatePaymentRefundRequired(boolean latePaymentRefundRequired) { this.latePaymentRefundRequired = latePaymentRefundRequired; }
    public BigDecimal getRefundedAmountMad() { return refundedAmountMad; }
    public void setRefundedAmountMad(BigDecimal refundedAmountMad) { this.refundedAmountMad = refundedAmountMad; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getSimulationScenario() { return simulationScenario; }
    public void setSimulationScenario(String simulationScenario) { this.simulationScenario = simulationScenario; }
    public String getCardLast4Masked() { return cardLast4Masked; }
    public void setCardLast4Masked(String cardLast4Masked) { this.cardLast4Masked = cardLast4Masked; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String invoiceNumber) { this.invoiceNumber = invoiceNumber; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
