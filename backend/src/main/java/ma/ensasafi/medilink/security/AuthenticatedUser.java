package ma.ensasafi.medilink.security;

import ma.ensasafi.medilink.domain.enums.SystemRole;

import java.util.Set;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String email,
        String fullName,
        SystemRole primaryRole,
        Set<UUID> authorizedClinicIds,
        UUID sessionId
) {
    public boolean hasAccessToClinic(UUID clinicId) {
        if (primaryRole == SystemRole.SUPER_ADMIN) {
            return true;
        }
        return clinicId != null && authorizedClinicIds != null && authorizedClinicIds.contains(clinicId);
    }
}
