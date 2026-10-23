package com.cloudbrain.registration.dto;

import jakarta.validation.constraints.NotNull;

public record RegistrationCancelRequest(
        @NotNull(message = "挂号 ID 不能为空") Long registrationId
) {
}
