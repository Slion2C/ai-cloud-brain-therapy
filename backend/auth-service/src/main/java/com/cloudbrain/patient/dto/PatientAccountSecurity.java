package com.cloudbrain.patient.dto;

public record PatientAccountSecurity(
        String username,
        String phone,
        boolean passwordLoginEnabled,
        boolean usernameConfigurable,
        boolean phoneBindingRequired,
        boolean phoneEditable
) {
    public PatientAccountSecurity(String username, String phone, boolean passwordLoginEnabled,
                                  boolean usernameConfigurable) {
        this(username, phone, passwordLoginEnabled, usernameConfigurable, false, false);
    }
}
