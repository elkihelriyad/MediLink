package ma.ensasafi.medilink.payment;

import java.math.BigDecimal;

/**
 * Port / Adapter (Strategy pattern) pour les prestataires de paiement MediLink.
 * Implémentation par défaut : SimulatedCmiGateway (hors-ligne, conforme E1/PCI-DSS).
 * Extension prête : StripeSandboxGateway (activable via medilink.payment.provider=stripe-sandbox).
 */
public interface PaymentGatewayProvider {

    record GatewayChargeRequest(
            BigDecimal amountMad,
            String currency,
            String scenario,
            String maskedLast4,
            String holderName,
            String idempotencyKey
    ) {}

    record GatewayChargeResult(
            boolean approved,
            String providerSessionRef,
            String failureReason
    ) {}

    String providerCode();

    GatewayChargeResult charge(GatewayChargeRequest request);
}
