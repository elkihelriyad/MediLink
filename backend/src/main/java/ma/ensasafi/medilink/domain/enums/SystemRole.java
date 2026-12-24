package ma.ensasafi.medilink.domain.enums;

public enum SystemRole {
    PATIENT,
    DOCTOR,
    SECRETARY,
    CLINIC_ADMIN,
    SUPER_ADMIN;

    public boolean requiresMandatory2fa() {
        return this == DOCTOR || this == CLINIC_ADMIN || this == SUPER_ADMIN;
    }
}
