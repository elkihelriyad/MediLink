package ma.ensasafi.medilink.domain.repository;

import ma.ensasafi.medilink.domain.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {
    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);
    List<PaymentTransaction> findByAppointmentIdOrderByCreatedAtDesc(UUID appointmentId);
    List<PaymentTransaction> findByPatientIdOrderByCreatedAtDesc(UUID patientId);
    List<PaymentTransaction> findByClinicIdOrderByCreatedAtDesc(UUID clinicId);
}
