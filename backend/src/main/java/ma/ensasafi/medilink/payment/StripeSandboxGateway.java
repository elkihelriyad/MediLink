package ma.ensasafi.medilink.payment;

import ma.ensasafi.medilink.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Intégration Stripe en attente du raccordement des paiements et des webhooks.
 * La sélection du fournisseur stripe-sandbox ne déclenche aucun débit.
 */
@Component
@ConditionalOnProperty(name = "medilink.payment.provider", havingValue = "stripe-sandbox")
public class StripeSandboxGateway implements PaymentGatewayProvider {

    private final String secretKey;

    public StripeSandboxGateway(@Value("${medilink.payment.stripe.secret-key:}") String secretKey) {
        this.secretKey = secretKey;
    }

    @Override
    public String providerCode() {
        return "STRIPE_SANDBOX";
    }

    @Override
    public GatewayChargeResult charge(GatewayChargeRequest request) {
        if (secretKey == null || secretKey.isBlank()) {
            throw ApiException.badRequest(
                    "STRIPE_NOT_CONFIGURED",
                    "Clé secrète Stripe sandbox manquante (MEDILINK_STRIPE_SECRET_KEY)."
            );
        }
        throw ApiException.badRequest(
                "STRIPE_WEBHOOK_REQUIRED",
                "L'adaptateur Stripe Sandbox est déclaré et prêt à être branché sur PaymentIntents + webhook."
        );
    }
}
