package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.CaptchaService;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.auth.service.LoginAttemptService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientPhoneBinding;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.patient.dto.PatientProfile;
import com.cloudbrain.patient.dto.PatientInfoUpdateRequest;
import com.cloudbrain.patient.dto.PatientRegisterRequest;
import com.cloudbrain.patient.dto.PatientAccountSecurity;
import com.cloudbrain.patient.dto.PatientAccountCredentialsRequest;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.patient.repository.PatientPhoneBindingRepository;
import com.cloudbrain.rbac.service.RbacService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

@Service
public class PatientAuthService {

    public static final String PRIVACY_POLICY_VERSION = "privacy-v1";
    public static final String SENSITIVE_DATA_POLICY_VERSION = "sensitive-v1";

    private final PatientRepository patientRepository;
    private final PatientPhoneBindingRepository phoneBindings;
    private final PasswordEncoder passwordEncoder;
    private final CaptchaService captchaService;
    private final JwtTokenService jwtTokenService;
    private final RbacService rbacService;
    private final LoginAttemptService loginAttemptService;

    @Autowired
    public PatientAuthService(PatientRepository patientRepository,
                              PatientPhoneBindingRepository phoneBindings,
                              PasswordEncoder passwordEncoder,
                              CaptchaService captchaService,
                              JwtTokenService jwtTokenService,
                              RbacService rbacService,
                              LoginAttemptService loginAttemptService) {
        this.patientRepository = patientRepository;
        this.phoneBindings = phoneBindings;
        this.passwordEncoder = passwordEncoder;
        this.captchaService = captchaService;
        this.jwtTokenService = jwtTokenService;
        this.rbacService = rbacService;
        this.loginAttemptService = loginAttemptService;
    }

    /** Convenience constructor for unit tests that do not exercise login throttling. */
    public PatientAuthService(PatientRepository patientRepository,
                              PatientPhoneBindingRepository phoneBindings,
                              PasswordEncoder passwordEncoder,
                              CaptchaService captchaService,
                              JwtTokenService jwtTokenService,
                              RbacService rbacService) {
        this(patientRepository, phoneBindings, passwordEncoder, captchaService, jwtTokenService, rbacService,
                new LoginAttemptService());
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
        String phone = requirePhone(request.phone());
        if (patientRepository.findByUsername(username).isPresent()) {
            throw new BusinessException(400, "账号已存在");
        }
        if (!hasText(request.captchaToken()) || request.captchaCode() == null
                || !request.captchaCode().matches("[0-9]{6}")) {
            throw new BusinessException(400, "注册患者账号需要验证手机号的短信验证码");
        }
        captchaService.verify(request.captchaToken(), request.captchaCode(), phone);
        PatientPhoneBinding binding = reservePhone(phone);
        if (binding.getPatientId() != null || !patientRepository.findTop2ByPhone(phone).isEmpty()) {
            throw new BusinessException(400, "该手机号已绑定患者账号，请使用手机号登录");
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
        patient = patientRepository.saveAndFlush(patient);
        binding.bind(patient.getId());
        phoneBindings.save(binding);
        return PatientProfile.from(patient);
    }

    @Transactional
    public PatientLoginResponse login(PatientLoginRequest request) {
        return login(request, null);
    }

    @Transactional
    public PatientLoginResponse login(PatientLoginRequest request, String clientIp) {
        String identifier = normalize(request.username());
        loginAttemptService.checkAllowed("patient", identifier, clientIp);
        try {
            PatientLoginResponse response = doLogin(request);
            loginAttemptService.recordSuccess("patient", identifier, clientIp);
            return response;
        } catch (BusinessException exception) {
            loginAttemptService.recordFailure("patient", identifier, clientIp);
            throw exception;
        }
    }

    private PatientLoginResponse doLogin(PatientLoginRequest request) {
        // Older published clients submit a phone and captcha without a mode.
        // They must still prove ownership of that phone through the SMS provider.
        String identifier = normalize(request.username());
        boolean legacyPhoneCode = !hasText(request.loginMode()) && identifier != null
                && identifier.matches("1[0-9]{10}")
                && hasText(request.captchaToken()) && hasText(request.captchaCode());
        String mode = hasText(request.loginMode()) ? request.loginMode()
                : legacyPhoneCode ? "PHONE_CODE" : "PASSWORD";
        Patient patient;
        boolean newlyRegistered = false;
        if ("PHONE_CODE".equals(mode)) {
            String phone = requirePhone(request.username());
            if (!hasText(request.captchaToken()) || request.captchaCode() == null
                    || !request.captchaCode().matches("[0-9]{6}")) {
                throw new BusinessException("请先获取验证码并输入6位验证码");
            }
            captchaService.verify(request.captchaToken(), request.captchaCode(), phone);
            var resolution = resolvePhoneLogin(phone, request.privacyConsent());
            patient = resolution.patient();
            newlyRegistered = resolution.newlyRegistered();
        } else if ("PASSWORD".equals(mode)) {
            if (!hasText(request.password())) throw new BusinessException("密码不能为空");
            patient = patientRepository.findByUsername(normalize(request.username()))
                    .orElseThrow(() -> new BusinessException("账号或密码错误"));
            if (!patient.isPasswordLoginEnabled()
                    || !passwordEncoder.matches(request.password(), patient.getPasswordHash())
                    || !Boolean.TRUE.equals(patient.getEnabled())) {
                // Do not reveal whether the account exists, has no password, is
                // disabled, or the password is wrong.
                throw new BusinessException("账号或密码错误");
            }
            // Preserve legacy requests that provide both a password and a code.
            if (hasText(request.captchaToken()) || hasText(request.captchaCode())) {
                captchaService.verify(request.captchaToken(), request.captchaCode(), patient.getPhone());
            }
        } else {
            throw new BusinessException("不支持的登录方式");
        }
        if (!"PASSWORD".equals(mode) && !Boolean.TRUE.equals(patient.getEnabled())) {
            throw new BusinessException("账号不可用");
        }
        return loginResponse(patient, newlyRegistered);
    }

    private PatientLoginResponse loginResponse(Patient patient, boolean newlyRegistered) {
        String token = jwtTokenService.createPatientToken(patient.getId(), patient.getUsername());
        return new PatientLoginResponse(token, "Bearer", jwtTokenService.expiresInSeconds(), PatientProfile.from(patient),
                rbacService.loginUserInfo("PATIENT", patient.getId(), patient.getUsername(), patient.getName(),
                        "patient"), newlyRegistered, !patient.isProfileCompleted());
    }

    private PhoneLoginResolution resolvePhoneLogin(String phone, Boolean privacyConsent) {
        PatientPhoneBinding binding = reservePhone(phone);
        // Legacy duplicates are deliberately not merged, even if a binding was created earlier.
        var matches = patientRepository.findTop2ByPhone(phone);
        if (matches.size() > 1) {
            throw new BusinessException("该手机号绑定多个账号，请使用账号密码登录");
        }
        if (!matches.isEmpty()) {
            Patient patient = matches.get(0);
            if (binding.getPatientId() != null && !Objects.equals(binding.getPatientId(), patient.getId())) {
                throw new BusinessException("手机号绑定状态异常，请联系管理员");
            }
            binding.bind(patient.getId());
            phoneBindings.save(binding);
            return new PhoneLoginResolution(patient, false);
        }
        if (binding.getPatientId() != null) {
            throw new BusinessException("手机号绑定状态异常，请联系管理员");
        }
        if (!Boolean.TRUE.equals(privacyConsent)) {
            throw new BusinessException(400, "首次使用手机号登录，请先同意用户协议与隐私政策");
        }
        // No medical facts or default password are invented during phone registration.
        Patient patient = new Patient("p_" + UUID.randomUUID().toString().replace("-", ""),
                passwordEncoder.encode(UUID.randomUUID().toString().replace("-", "")
                        + UUID.randomUUID().toString().replace("-", "")), "", phone);
        patient.disablePasswordLogin();
        patient.requireProfileCompletion();
        patient.recordAccountPrivacyConsent(PRIVACY_POLICY_VERSION);
        patient = patientRepository.saveAndFlush(patient);
        binding.bind(patient.getId());
        phoneBindings.save(binding);
        return new PhoneLoginResolution(patient, true);
    }

    private record PhoneLoginResolution(Patient patient, boolean newlyRegistered) { }

    private PatientPhoneBinding reservePhone(String phone) {
        // INSERT IGNORE waits for any concurrent reservation; FOR UPDATE then reads its committed owner.
        phoneBindings.reserve(phone);
        return phoneBindings.findLockedByPhone(phone)
                .orElseThrow(() -> new BusinessException(503, "手机号绑定暂不可用，请稍后重试"));
    }

    @Transactional(readOnly = true)
    public PatientProfile currentProfile(Long patientId) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        if (!Boolean.TRUE.equals(patient.getEnabled())) {
            throw new BusinessException(403, "账号不可用");
        }
        return PatientProfile.fromFull(patient);
    }

    @Transactional(readOnly = true)
    public PatientAccountSecurity accountSecurity(Long patientId) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        requireCompleteEnabledPatient(patient);
        String phone = normalize(patient.getPhone());
        boolean validPhone = validPhone(phone);
        var ownedBinding = phoneBindings.findByPatientId(patientId);
        if (ownedBinding.isPresent() && !Objects.equals(ownedBinding.get().getPhone(), phone)) {
            throw new BusinessException(409, "手机号绑定状态异常，请联系管理员");
        }
        var binding = validPhone ? phoneBindings.findById(phone) : java.util.Optional.<PatientPhoneBinding>empty();
        if (binding.isPresent() && binding.get().getPatientId() != null
                && !Objects.equals(binding.get().getPatientId(), patientId)) {
            throw new BusinessException(409, "手机号绑定状态异常，请联系管理员");
        }
        boolean bindingRequired = binding.isEmpty() || binding.get().getPatientId() == null;
        return new PatientAccountSecurity(patient.getUsername(), phone,
                patient.isPasswordLoginEnabled(), usernameConfigurable(patient), bindingRequired, !validPhone);
    }

    @Transactional
    public PatientLoginResponse configureAccountCredentials(Long patientId, PatientAccountCredentialsRequest request) {
        Patient patient = patientRepository.findLockedById(patientId)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        requireCompleteEnabledPatient(patient);
        validateNewPassword(request.password());
        String username = normalize(request.username());
        boolean firstUsername = usernameConfigurable(patient);
        if (firstUsername) {
            if (username == null || !username.matches("[A-Za-z][A-Za-z0-9_]{3,31}")) {
                throw new BusinessException("账号需为4到32位，以字母开头，只能包含字母、数字和下划线");
            }
            if (username.matches("p_[0-9a-f]{32}")) {
                throw new BusinessException("该账号格式由系统保留，请使用其他账号");
            }
        } else {
            if (hasText(username) && !Objects.equals(username, patient.getUsername())) {
                throw new BusinessException("登录账号设置后不允许修改");
            }
            username = patient.getUsername();
        }
        var existing = patientRepository.findByUsername(username);
        if (existing.isPresent() && !Objects.equals(existing.get().getId(), patientId)) {
            throw new BusinessException(409, "该登录账号已被使用，请更换账号");
        }
        String currentPhone = normalize(patient.getPhone());
        var ownedBinding = phoneBindings.findByPatientId(patientId);
        if (ownedBinding.isPresent() && !Objects.equals(ownedBinding.get().getPhone(), currentPhone)) {
            throw new BusinessException(409, "手机号绑定状态异常，请联系管理员");
        }
        String phone;
        if (validPhone(currentPhone)) {
            if (hasText(request.phone()) && !Objects.equals(normalize(request.phone()), currentPhone)) {
                throw new BusinessException(409, "请到个人资料中修改绑定手机号后再设置密码");
            }
            phone = currentPhone;
        } else {
            phone = requirePhone(request.phone());
        }
        PatientPhoneBinding binding = reservePhone(phone);
        var matches = patientRepository.findTop2ByPhone(phone);
        if (matches.size() > 1) {
            throw new BusinessException(409, "该手机号绑定多个账号，请联系管理员处理后再设置密码");
        }
        if ((binding.getPatientId() != null && !Objects.equals(binding.getPatientId(), patientId))
                || matches.stream().anyMatch(p -> !Objects.equals(p.getId(), patientId))) {
            throw new BusinessException(409, "手机号绑定状态异常，请联系管理员");
        }
        if (!hasText(request.captchaToken()) || request.captchaCode() == null
                || !request.captchaCode().matches("[0-9]{6}")) {
            throw new BusinessException("请先获取验证码并输入6位验证码");
        }
        // Existing valid phones come exclusively from the locked account. Legacy accounts
        // without a usable phone may establish their first binding only after fresh SMS proof.
        captchaService.verify(request.captchaToken(), request.captchaCode(), phone);
        if (binding.getPatientId() == null) {
            binding.bind(patientId);
            phoneBindings.save(binding);
        }
        if (!Objects.equals(patient.getPhone(), phone)) patient.updatePhone(phone);
        if (firstUsername) patient.configureUsername(username);
        patient.updatePassword(passwordEncoder.encode(request.password()));
        try {
            patient = patientRepository.saveAndFlush(patient);
        } catch (DataIntegrityViolationException conflict) {
            throw new BusinessException(409, "该登录账号已被使用，请更换账号并重新获取验证码");
        }
        return loginResponse(patient, false);
    }

    private void requireCompleteEnabledPatient(Patient patient) {
        if (!Boolean.TRUE.equals(patient.getEnabled())) throw new BusinessException(403, "账号不可用");
        if (!patient.isProfileCompleted()) throw new BusinessException(403, "请先完善患者信息，再设置账号密码");
    }

    private boolean usernameConfigurable(Patient patient) {
        return !patient.isPasswordLoginEnabled()
                && patient.getUsername() != null && patient.getUsername().matches("p_[0-9a-f]{32}");
    }

    private void validateNewPassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 64
                || !password.matches("(?s).*[A-Za-z].*") || !password.matches("(?s).*[0-9].*")) {
            throw new BusinessException("密码必须为8到64位，且包含字母和数字");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException("密码UTF-8编码不能超过72字节，请减少中文或特殊字符");
        }
    }

    @Transactional
    public PatientProfile updateProfile(Long patientId, PatientInfoUpdateRequest request) {
        Patient patient = patientRepository.findLockedById(patientId)
                .orElseThrow(() -> new BusinessException(404, "患者不存在"));
        if (!Boolean.TRUE.equals(patient.getEnabled())) {
            throw new BusinessException(403, "账号不可用");
        }
        String name = normalize(request.name());
        if (!hasText(name) || name.length() > 32) throw new BusinessException("请输入32字以内的患者姓名");
        boolean completingProfile = !patient.isProfileCompleted();
        if (completingProfile && !Boolean.TRUE.equals(request.privacyConsent())) {
            throw new BusinessException(400, "请先同意隐私与个人信息处理说明");
        }
        if (completingProfile && !Boolean.TRUE.equals(request.sensitiveDataConsent())) {
            throw new BusinessException(400, "请单独同意敏感个人信息处理");
        }
        String phone = requirePhone(request.phone());
        if (!Objects.equals(patient.getPhone(), phone)) {
            if (!hasText(request.captchaToken()) || !hasText(request.captchaCode())) {
                throw new BusinessException(400, "修改登录手机号需要验证新手机号的短信验证码");
            }
            captchaService.verify(request.captchaToken(), request.captchaCode(), phone);
            PatientPhoneBinding binding = reservePhone(phone);
            if ((binding.getPatientId() != null && !Objects.equals(binding.getPatientId(), patientId))
                    || patientRepository.findTop2ByPhone(phone).stream().anyMatch(p -> !Objects.equals(p.getId(), patientId))) {
                throw new BusinessException(400, "该手机号已绑定其他患者账号");
            }
            // Release the old unique owner before assigning the new phone inside the same transaction.
            phoneBindings.releaseOtherPhones(patientId, phone);
            binding.bind(patientId);
            phoneBindings.save(binding);
        }
        String gender = normalizeGender(request.gender());
        patient.updateProfile(
                name,
                request.age(),
                gender,
                phone,
                blankToDefault(request.allergyHistory(), "未提供"),
                blankToDefault(request.pastHistory(), "未提供"),
                blankToDefault(request.currentMedication(), "未提供")
        );
        if (completingProfile) {
            patient.recordPrivacyConsent(PRIVACY_POLICY_VERSION, SENSITIVE_DATA_POLICY_VERSION);
            patient.completeProfile();
        }
        return PatientProfile.fromFull(patientRepository.save(patient));
    }

    private String requirePhone(String value) {
        String phone = normalize(value);
        if (!validPhone(phone)) throw new BusinessException("请输入11位手机号");
        return phone;
    }

    private boolean validPhone(String phone) {
        return phone != null && phone.matches("1[0-9]{10}");
    }

    private String normalize(String value) {
        return value == null ? null : value.trim();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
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
