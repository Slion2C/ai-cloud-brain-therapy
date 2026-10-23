package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.CaptchaService;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.patient.dto.PatientProfile;
import com.cloudbrain.patient.dto.PatientRegisterRequest;
import com.cloudbrain.patient.repository.PatientRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PatientAuthService {

    public static final String PRIVACY_POLICY_VERSION = "privacy-v1";
    public static final String SENSITIVE_DATA_POLICY_VERSION = "sensitive-v1";

    private final PatientRepository patientRepository;
    private final PasswordEncoder passwordEncoder;
    private final CaptchaService captchaService;
    private final JwtTokenService jwtTokenService;

    public PatientAuthService(PatientRepository patientRepository,
                              PasswordEncoder passwordEncoder,
                              CaptchaService captchaService,
                              JwtTokenService jwtTokenService) {
        this.patientRepository = patientRepository;
        this.passwordEncoder = passwordEncoder;
        this.captchaService = captchaService;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public PatientProfile register(PatientRegisterRequest request) {
        if (!Boolean.TRUE.equals(request.privacyConsent())) {
            throw new BusinessException(400, "请先同意隐私与敏感个人信息处理说明");
        }
        if (!Boolean.TRUE.equals(request.sensitiveDataConsent())) {
            throw new BusinessException(400, "请单独同意敏感个人信息处理");
        }
        String username = normalize(request.username());
        String phone = normalize(request.phone());
        if (patientRepository.findByUsername(username).isPresent()) {
            throw new BusinessException(400, "账号已存在");
        }
        Patient patient = new Patient(
                username,
                passwordEncoder.encode(request.password()),
                normalize(request.name()),
                phone
        );
        patient.updateProfile(
                normalize(request.name()),
                request.age(),
                normalizeGender(request.gender()),
                phone,
                blankToDefault(request.allergyHistory(), "无"),
                blankToDefault(request.pastHistory(), "无重大既往史"),
                blankToDefault(request.currentMedication(), "无")
        );
        patient.recordPrivacyConsent(PRIVACY_POLICY_VERSION, SENSITIVE_DATA_POLICY_VERSION);
        return PatientProfile.from(patientRepository.save(patient));
    }

    @Transactional
    public PatientLoginResponse login(PatientLoginRequest request) {
        Patient patient = patientRepository.findByUsername(request.username())
                .orElseThrow(() -> new BusinessException("账号不存在"));
        if (!Boolean.TRUE.equals(patient.getEnabled())) {
            throw new BusinessException("账号不可用");
        }
        if (!passwordEncoder.matches(request.password(), patient.getPasswordHash())) {
            throw new BusinessException("账号或密码错误");
        }
        if (request.captchaToken() != null && !request.captchaToken().isBlank()
                || request.captchaCode() != null && !request.captchaCode().isBlank()) {
            captchaService.verify(request.captchaToken(), request.captchaCode());
        }
        String token = jwtTokenService.createPatientToken(patient.getId(), patient.getUsername());
        return new PatientLoginResponse(token, "Bearer", jwtTokenService.expiresInSeconds(), PatientProfile.from(patient));
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private String blankToDefault(String value, String defaultValue) {
        String normalized = normalize(value);
        return normalized == null || normalized.isBlank() ? defaultValue : normalized;
    }

    private String normalizeGender(String gender) {
        String normalized = normalize(gender);
        if (normalized == null || normalized.isBlank()) {
            return "未知";
        }
        if (!"男".equals(normalized) && !"女".equals(normalized) && !"未知".equals(normalized)) {
            throw new BusinessException(400, "性别只能是男、女或未知");
        }
        return normalized;
    }
}
