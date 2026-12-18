package com.cloudbrain.registration.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class ClinicClockConfiguration {

    public static final ZoneId CLINIC_ZONE = ZoneId.of("Asia/Shanghai");

    @Bean
    public Clock clinicClock() {
        return Clock.system(CLINIC_ZONE);
    }
}
