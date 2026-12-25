package ma.ensasafi.medilink.payment;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Passerelle de paiement simulée façon CMI Maroc (mode test/soutenance).
 * Aucun numéro de carte complet (PAN) ni cryptogramme CVC n'est traité ni stocké.
 */
@Component
@ConditionalOnProperty(name = "medilink.payment.provider", havingValue = "simulated", matchIfMissing = true)
public class SimulatedCmiGateway implements PaymentGatewayProvider {

    @Override
    public String providerCode() {
        return "SIMULATED_CMI";
    }

    @Override
    public GatewayChargeResult charge(GatewayChargeRequest request) {
        String ref = "CMI-SIM-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        String scenario = request.scenario() != null ? request.scenario().trim().toUpperCase() : "APPROVE";

        return switch (scenario) {
            case "APPROVE" -> new GatewayChargeResult(true, ref, null);
            case "INSUFFICIENT_FUNDS" -> new GatewayChargeResult(
                    false,
                    ref,
                    "Paiement refusé par la banque émettrice : provision insuffisante (carte de test •••• "
                            + request.maskedLast4() + ")."
            );
            case "NETWORK_TIMEOUT" -> new GatewayChargeResult(
                    false,
                    ref,
                    "Délai d’attente dépassé auprès de la passerelle de paiement. Aucun montant n’a été débité — vous pouvez réessayer."
            );
            default -> new GatewayChargeResult(
                    false,
                    ref,
                    "Transaction refusée par le simulateur de paiement (scénario : " + scenario + ")."
            );
        };
    }
}
