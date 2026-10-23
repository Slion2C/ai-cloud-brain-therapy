package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.CaptchaService;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.auth.controller.InternalAdminAuthController;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.doctor.service.StudentAccountQuery;
import com.cloudbrain.rbac.repository.RbacRoleRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientPhoneBinding;
import com.cloudbrain.patient.dto.PatientInfoUpdateRequest;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.patient.dto.PatientRegisterRequest;
import com.cloudbrain.patient.dto.PatientAccountCredentialsRequest;
import com.cloudbrain.patient.repository.PatientPhoneBindingRepository;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.rbac.service.RbacService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Uses real transactions, unique constraints and row locks; only external SMS/JWT/RBAC are mocked. */
@SpringBootTest(classes = PatientPhoneOnboardingIntegrationTest.DatabaseConfig.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:phone-onboarding;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.cloud.config.enabled=false", "spring.cloud.config.import-check.enabled=false",
        "eureka.client.enabled=false", "spring.flyway.enabled=false"
})
class PatientPhoneOnboardingIntegrationTest {
    private static final String PHONE = "13800138000";
    @Autowired PatientAuthService service;
    @Autowired InternalAdminAuthController admin;
    @Autowired PatientRepository patients;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @MockBean CaptchaService captcha;
    @MockBean JwtTokenService tokens;
    @MockBean RbacService rbac;

    @BeforeEach
    void resetDatabase() {
        jdbc.update("delete from patient_phone_binding");
        jdbc.update("delete from patient");
        reset(captcha, tokens, rbac);
        when(tokens.createPatientToken(anyLong(), anyString())).thenAnswer(i -> "token-" + i.getArgument(0));
        when(tokens.expiresInSeconds()).thenReturn(7200L);
    }

    private PatientLoginRequest phone(String phone, boolean consent) {
        return new PatientLoginRequest(phone, "", "654321", "verified-token", false, null, "PHONE_CODE", consent);
    }

    private PatientInfoUpdateRequest profile(String phone, Boolean privacy, Boolean sensitive, String token, String code) {
        return new PatientInfoUpdateRequest("测试患者", 28, "女", phone,
                "未提供", "未提供", "未提供", privacy, sensitive, token, code);
    }

    private InternalAdminAuthController.PatientSaveRequest adminPatient(Long id, String username, String phone) {
        return new InternalAdminAuthController.PatientSaveRequest(id, username, "safe-password", "测试患者", phone,
                28, "女", "未提供", "未提供", "未提供");
    }

    @Test
    void administratorCreationReservesPhoneAndPhoneLoginReusesPatient() {
        Long id = admin.savePatient(adminPatient(null, "admin-created", PHONE)).data().patientId();
        assertThat(service.login(phone(PHONE, false)).patient().patientId()).isEqualTo(id);
        assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                .isEqualTo(id);
        assertThatThrownBy(() -> admin.savePatient(adminPatient(null, "admin-duplicate", PHONE)))
                .hasMessage("该手机号已绑定患者账号，不能重复使用");
        assertThat(patients.count()).isEqualTo(1);
    }

    @Test
    void administratorCannotChangePatientLoginPhoneWithoutOwnershipProof() {
        Long id = admin.savePatient(adminPatient(null, "admin-created", PHONE)).data().patientId();
        assertThatThrownBy(() -> admin.savePatient(adminPatient(id, "admin-created", "13900139000")))
                .hasMessage("修改登录手机号需要患者本人在患者端完成短信验证");
        assertThat(patients.findById(id).orElseThrow().getPhone()).isEqualTo(PHONE);
        assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                .isEqualTo(id);
    }

    @Test
    void administratorCreationAndFirstPhoneLoginShareTheSameReservation() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var administrative = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try { return admin.savePatient(adminPatient(null, "admin-race", PHONE)).data().patientId(); }
                catch (BusinessException exception) {
                    assertThat(exception).hasMessage("该手机号已绑定患者账号，不能重复使用");
                    return null;
                }
            });
            var verifiedPhone = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return service.login(phone(PHONE, true)).patient().patientId();
            });
            Long adminId = administrative.get(15, TimeUnit.SECONDS);
            Long phoneId = verifiedPhone.get(15, TimeUnit.SECONDS);
            if (adminId != null) assertThat(adminId).isEqualTo(phoneId);
            assertThat(patients.count()).isEqualTo(1);
            assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                    .isEqualTo(phoneId);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void verifiedFirstLoginCreatesOnlyAccountAndReturningLoginReusesIncompleteProfile() {
        PatientLoginResponse first = service.login(phone(PHONE, true));
        Patient created = patients.findById(first.patient().patientId()).orElseThrow();
        assertThat(first.newlyRegistered()).isTrue();
        assertThat(first.profileCompletionRequired()).isTrue();
        assertThat(first.patient().profileCompleted()).isFalse();
        assertThat(first.patient().passwordLoginEnabled()).isFalse();
        assertThat(created.isPasswordLoginEnabled()).isFalse();
        assertThat(created.getUsername()).startsWith("p_").doesNotContain(PHONE);
        assertThat(created.getName()).isEmpty();
        assertThat(created.getAge()).isNull();
        assertThat(created.getGender()).isNull();
        assertThat(created.getAllergyHistory()).isNull();
        assertThat(created.getPastHistory()).isNull();
        assertThat(created.getCurrentMedication()).isNull();
        assertThat(created.getEnabled()).isTrue();
        assertThat(passwords.matches("123456", created.getPasswordHash())).isFalse();
        assertThat(created.getPrivacyConsentAt()).isNotNull();
        assertThat(created.getSensitiveDataConsentAt()).isNull();
        PatientLoginResponse second = service.login(phone(PHONE, false));
        assertThat(second.newlyRegistered()).isFalse();
        assertThat(second.profileCompletionRequired()).isTrue();
        assertThat(second.patient().patientId()).isEqualTo(first.patient().patientId());
        assertThat(patients.count()).isEqualTo(1);
    }

    @Test
    void invalidCodeAndMissingConsentCreateNoPatientOrReservation() {
        doThrow(new BusinessException("验证码错误")).when(captcha).verify(anyString(), anyString(), anyString());
        assertThatThrownBy(() -> service.login(phone(PHONE, true))).hasMessage("验证码错误");
        assertThat(patients.count()).isZero();
        reset(captcha);
        assertThatThrownBy(() -> service.login(phone(PHONE, false)))
                .hasMessage("首次使用手机号登录，请先同意用户协议与隐私政策");
        assertThat(patients.count()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isZero();
    }

    @Test
    void firstProfileSaveRequiresBothConsentFlagsAndKeepsVerifiedPhone() {
        Long id = service.login(phone(PHONE, true)).patient().patientId();
        assertThatThrownBy(() -> service.updateProfile(id, profile(PHONE, null, null, null, null)))
                .hasMessage("请先同意隐私与个人信息处理说明");
        assertThatThrownBy(() -> service.updateProfile(id, profile(PHONE, true, false, null, null)))
                .hasMessage("请单独同意敏感个人信息处理");
        assertThat(patients.findById(id).orElseThrow().isProfileCompleted()).isFalse();
        var completed = service.updateProfile(id, profile(PHONE, true, true, null, null));
        assertThat(completed.profileCompleted()).isTrue();
        assertThat(completed.phone()).isEqualTo(PHONE);
        Patient saved = patients.findById(id).orElseThrow();
        assertThat(saved.getPrivacyPolicyVersion()).isEqualTo(PatientAuthService.PRIVACY_POLICY_VERSION);
        assertThat(saved.getSensitiveDataPolicyVersion()).isEqualTo(PatientAuthService.SENSITIVE_DATA_POLICY_VERSION);
        assertThat(saved.getSensitiveDataConsentAt()).isNotNull();
        assertThat(service.login(phone(PHONE, false)).profileCompletionRequired()).isFalse();
        var consentAt = saved.getSensitiveDataConsentAt();
        service.updateProfile(id, profile(PHONE, null, null, null, null));
        assertThat(patients.findById(id).orElseThrow().getSensitiveDataConsentAt()).isEqualTo(consentAt);
    }

    @Test
    void profileCannotCompleteWithoutNameOrUseAnUnverifiedNewPhone() {
        Long id = service.login(phone(PHONE, true)).patient().patientId();
        var unnamed = new PatientInfoUpdateRequest(" ", null, null, PHONE, null, null, null, true, true, null, null);
        assertThatThrownBy(() -> service.updateProfile(id, unnamed)).hasMessage("请输入32字以内的患者姓名");
        assertThatThrownBy(() -> service.updateProfile(id, profile("13900139000", true, true, null, null)))
                .hasMessage("修改登录手机号需要验证新手机号的短信验证码");
        assertThat(patients.findById(id).orElseThrow().getPhone()).isEqualTo(PHONE);
    }

    @Test
    void verifiedPhoneChangeMovesUniqueBindingAndRejectsAnotherOwnersPhone() {
        Long id = service.login(phone(PHONE, true)).patient().patientId();
        service.updateProfile(id, profile(PHONE, true, true, null, null));
        String newPhone = "13900139000";
        service.updateProfile(id, profile(newPhone, null, null, "new-token", "123456"));
        verify(captcha).verify("new-token", "123456", newPhone);
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding where phone=?", Long.class, PHONE)).isZero();
        assertThat(service.login(phone(newPhone, false)).patient().patientId()).isEqualTo(id);
        String occupied = "13700137000";
        service.login(phone(occupied, true));
        assertThatThrownBy(() -> service.updateProfile(id, profile(occupied, null, null, "occupied-token", "123456")))
                .hasMessage("该手机号已绑定其他患者账号");
        assertThat(patients.findById(id).orElseThrow().getPhone()).isEqualTo(newPhone);
    }

    @Test
    void legacyDuplicatePhonesRemainSeparateAndPasswordLoginStillWorks() {
        Patient a = patients.saveAndFlush(new Patient("legacy-a", passwords.encode("safe-password"), "甲", PHONE));
        Patient b = patients.saveAndFlush(new Patient("legacy-b", passwords.encode("other-password"), "乙", PHONE));
        assertThatThrownBy(() -> service.login(phone(PHONE, true)))
                .hasMessage("该手机号绑定多个账号，请使用账号密码登录");
        assertThat(patients.count()).isEqualTo(2);
        var response = service.login(new PatientLoginRequest("legacy-a", "safe-password", "", "", false, null));
        assertThat(response.patient().patientId()).isEqualTo(a.getId());
        assertThat(response.profileCompletionRequired()).isFalse();
        assertThat(patients.findById(b.getId())).isPresent();
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isZero();
    }

    @Test
    void manualRegistrationCannotClaimAlreadyBoundPhone() {
        service.login(phone(PHONE, true));
        var request = new PatientRegisterRequest("manual", "safe-password", "测试患者", PHONE,
                null, null, null, null, null, true, true, "manual-token", "123456");
        assertThatThrownBy(() -> service.register(request)).hasMessage("该手机号已绑定患者账号，请使用手机号登录");
        assertThat(patients.count()).isEqualTo(1);
    }

    @Test
    void manualRegistrationWithoutSmsCannotReserveAnotherPersonsPhone() {
        var request = new PatientRegisterRequest("manual", "safe-password", "测试患者", PHONE,
                null, null, null, null, null, true, true);
        assertThatThrownBy(() -> service.register(request))
                .hasMessage("注册患者账号需要验证手机号的短信验证码");
        assertThat(patients.count()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isZero();
        verifyNoInteractions(captcha);
    }

    @Test
    void manualRegistrationWrongSmsCreatesNoAccountOrBinding() {
        doThrow(new BusinessException("验证码错误")).when(captcha).verify("manual-token", "123456", PHONE);
        var request = new PatientRegisterRequest("manual", "safe-password", "测试患者", PHONE,
                null, null, null, null, null, true, true, "manual-token", "123456");
        assertThatThrownBy(() -> service.register(request)).hasMessage("验证码错误");
        assertThat(patients.count()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isZero();
    }

    @Test
    void manualRegistrationVerifiedPhoneKeepsPasswordLoginAndPhoneOwnership() {
        var request = new PatientRegisterRequest("manual", "safe-password", "测试患者", PHONE,
                24, "女", "未提供", "未提供", "未提供", true, true, "manual-token", "123456");
        var registered = service.register(request);
        verify(captcha).verify("manual-token", "123456", PHONE);
        assertThat(registered.profileCompleted()).isTrue();
        assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                .isEqualTo(registered.patientId());
        var login = service.login(new PatientLoginRequest("manual", "safe-password", "", "", false, null));
        assertThat(login.patient().patientId()).isEqualTo(registered.patientId());
        assertThat(service.login(phone(PHONE, false)).patient().patientId()).isEqualTo(registered.patientId());
    }

    @Test
    void simultaneousVerifiedFirstLoginsCreateOnePatientAndOnePhoneOwner() throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        doAnswer(i -> { start.await(5, TimeUnit.SECONDS); return null; })
                .when(captcha).verify(anyString(), anyString(), eq(PHONE));
        var executor = Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(() -> service.login(phone(PHONE, true)));
            var b = executor.submit(() -> service.login(phone(PHONE, true)));
            PatientLoginResponse first = a.get(15, TimeUnit.SECONDS);
            PatientLoginResponse second = b.get(15, TimeUnit.SECONDS);
            assertThat(first.patient().patientId()).isEqualTo(second.patient().patientId());
            assertThat(List.of(first.newlyRegistered(), second.newlyRegistered())).containsExactlyInAnyOrder(true, false);
            assertThat(patients.count()).isEqualTo(1);
            assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private Long completedPhoneAccount(String phone) {
        Long id = service.login(phone(phone, true)).patient().patientId();
        service.updateProfile(id, profile(phone, true, true, null, null));
        return id;
    }

    private PatientAccountCredentialsRequest credentials(String username, String password) {
        return new PatientAccountCredentialsRequest(username, password, "credentials-token", "654321");
    }

    @Test
    void phoneOnlyAccountsMustCompleteProfileAndCannotUseRandomPasswordHash() {
        var account = service.login(phone(PHONE, true)).patient();
        assertThatThrownBy(() -> service.login(new PatientLoginRequest(account.username(), "Password8", "", "", false, null)))
                .hasMessageContaining("尚未设置登录密码");
        assertThatThrownBy(() -> service.accountSecurity(account.patientId())).hasMessageContaining("先完善患者信息");
        assertThatThrownBy(() -> service.configureAccountCredentials(account.patientId(), credentials("patient_new", "Password8")))
                .hasMessageContaining("先完善患者信息");
        assertThat(patients.findById(account.patientId()).orElseThrow().isPasswordLoginEnabled()).isFalse();
    }

    @Test
    void firstCredentialSetupVerifiesOwnPhoneAndKeepsPatientAndPhoneBindingStable() {
        Long id = completedPhoneAccount(PHONE);
        var security = service.accountSecurity(id);
        assertThat(security.phone()).isEqualTo(PHONE);
        assertThat(security.usernameConfigurable()).isTrue();
        assertThat(security.passwordLoginEnabled()).isFalse();
        assertThat(security.phoneBindingRequired()).isFalse();
        assertThat(security.phoneEditable()).isFalse();
        var result = service.configureAccountCredentials(id, credentials("my_patient", "Password8"));
        verify(captcha).verify("credentials-token", "654321", PHONE);
        verify(tokens).createPatientToken(id, "my_patient");
        assertThat(result.patient().patientId()).isEqualTo(id);
        assertThat(result.patient().username()).isEqualTo("my_patient");
        assertThat(result.patient().passwordLoginEnabled()).isTrue();
        assertThat(result.newlyRegistered()).isFalse();
        assertThat(service.accountSecurity(id).usernameConfigurable()).isFalse();
        assertThat(service.login(new PatientLoginRequest("my_patient", "Password8", "", "", false, null))
                .patient().patientId()).isEqualTo(id);
        assertThat(service.login(phone(PHONE, false)).patient().patientId()).isEqualTo(id);
        assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                .isEqualTo(id);
        assertThat(patients.count()).isEqualTo(1);
    }

    @Test
    void legacyAccountWithoutUsablePhoneCanBindVerifiedPhoneAndKeepItsPatientId() {
        Patient legacy = patients.saveAndFlush(new Patient("legacy_no_phone", passwords.encode("OldPassword8"),
                "测试患者", ""));
        var security = service.accountSecurity(legacy.getId());
        assertThat(security.phoneBindingRequired()).isTrue();
        assertThat(security.phoneEditable()).isTrue();
        assertThat(security.usernameConfigurable()).isFalse();
        var result = service.configureAccountCredentials(legacy.getId(),
                new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", PHONE));
        verify(captcha).verify("binding-token", "654321", PHONE);
        assertThat(result.patient().patientId()).isEqualTo(legacy.getId());
        assertThat(result.patient().phone()).isEqualTo("138****8000");
        assertThat(service.accountSecurity(legacy.getId()).phone()).isEqualTo(PHONE);
        assertThat(service.login(phone(PHONE, false)).patient().patientId()).isEqualTo(legacy.getId());
        assertThat(service.login(new PatientLoginRequest("legacy_no_phone", "NewPassword9", "", "", false, null))
                .patient().patientId()).isEqualTo(legacy.getId());
        assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                .isEqualTo(legacy.getId());
        assertThat(service.accountSecurity(legacy.getId()).phoneBindingRequired()).isFalse();
        assertThat(service.accountSecurity(legacy.getId()).phoneEditable()).isFalse();
        assertThat(patients.count()).isEqualTo(1);
    }

    @Test
    void legacyValidPhoneWithoutBindingCanBeVerifiedButCannotBeReplacedByCredentialRequest() {
        Patient legacy = patients.saveAndFlush(new Patient("legacy_phone", passwords.encode("OldPassword8"),
                "测试患者", PHONE));
        var security = service.accountSecurity(legacy.getId());
        assertThat(security.phoneBindingRequired()).isTrue();
        assertThat(security.phoneEditable()).isFalse();
        assertThatThrownBy(() -> service.configureAccountCredentials(legacy.getId(),
                new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", "13900139000")))
                .hasMessage("请到个人资料中修改绑定手机号后再设置密码");
        verifyNoInteractions(captcha);
        var result = service.configureAccountCredentials(legacy.getId(),
                new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", PHONE));
        assertThat(result.patient().patientId()).isEqualTo(legacy.getId());
        assertThat(result.patient().phone()).isEqualTo("138****8000");
        assertThat(service.accountSecurity(legacy.getId()).phone()).isEqualTo(PHONE);
        verify(captcha).verify("binding-token", "654321", PHONE);
        assertThat(service.accountSecurity(legacy.getId()).phoneBindingRequired()).isFalse();
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isEqualTo(1);
    }

    @Test
    void boundPhoneCannotBeChangedWithFreshSmsForAnotherNumber() {
        Long id = completedPhoneAccount(PHONE);
        reset(captcha);
        assertThatThrownBy(() -> service.configureAccountCredentials(id,
                new PatientAccountCredentialsRequest("my_patient", "NewPassword9", "other-token", "654321", "13900139000")))
                .hasMessage("请到个人资料中修改绑定手机号后再设置密码");
        verifyNoInteractions(captcha);
        assertThat(patients.findById(id).orElseThrow().getPhone()).isEqualTo(PHONE);
        assertThat(patients.findById(id).orElseThrow().isPasswordLoginEnabled()).isFalse();
    }

    @Test
    void legacyPhoneWithSpacesIsNormalizedDuringVerifiedBindingSoPhoneLoginFindsSamePatient() {
        Patient legacy = patients.saveAndFlush(new Patient("legacy_spaces", passwords.encode("OldPassword8"),
                "测试患者", " " + PHONE + " "));
        var security = service.accountSecurity(legacy.getId());
        assertThat(security.phone()).isEqualTo(PHONE);
        assertThat(security.phoneEditable()).isFalse();
        assertThat(security.phoneBindingRequired()).isTrue();
        service.configureAccountCredentials(legacy.getId(),
                new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", PHONE));
        assertThat(patients.findById(legacy.getId()).orElseThrow().getPhone()).isEqualTo(PHONE);
        assertThat(service.login(phone(PHONE, false)).patient().patientId()).isEqualTo(legacy.getId());
        assertThat(patients.count()).isEqualTo(1);
    }

    @Test
    void firstBindingRequiresCorrectSmsAndDoesNotChangeAnyDataWhenVerificationFails() {
        Patient legacy = patients.saveAndFlush(new Patient("legacy_no_phone", passwords.encode("OldPassword8"),
                "测试患者", ""));
        doThrow(new BusinessException("验证码与手机号不匹配")).when(captcha)
                .verify("binding-token", "654321", PHONE);
        assertThatThrownBy(() -> service.configureAccountCredentials(legacy.getId(),
                new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", PHONE)))
                .hasMessage("验证码与手机号不匹配");
        assertThat(patients.findById(legacy.getId()).orElseThrow().getPhone()).isEmpty();
        assertThat(passwords.matches("OldPassword8", patients.findById(legacy.getId()).orElseThrow().getPasswordHash())).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from patient_phone_binding", Long.class)).isZero();
    }

    @Test
    void firstBindingCannotClaimAnotherPatientPhoneOrBypassMissingPhoneInput() {
        Long occupiedId = completedPhoneAccount(PHONE);
        Patient legacy = patients.saveAndFlush(new Patient("legacy_no_phone", passwords.encode("OldPassword8"),
                "测试患者", ""));
        reset(captcha);
        assertThatThrownBy(() -> service.configureAccountCredentials(legacy.getId(), credentials(null, "NewPassword9")))
                .hasMessage("请输入11位手机号");
        assertThatThrownBy(() -> service.configureAccountCredentials(legacy.getId(),
                new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", PHONE)))
                .hasMessage("手机号绑定状态异常，请联系管理员");
        verifyNoInteractions(captcha);
        assertThat(jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE))
                .isEqualTo(occupiedId);
        assertThat(patients.findById(legacy.getId()).orElseThrow().getPhone()).isEmpty();
    }

    @Test
    void concurrentLegacyAccountsCannotFirstBindTheSamePhone() throws Exception {
        Long firstId = patients.saveAndFlush(new Patient("legacy_first", passwords.encode("OldPassword8"), "测试患者", "")).getId();
        Long secondId = patients.saveAndFlush(new Patient("legacy_second", passwords.encode("OldPassword8"), "测试患者", "")).getId();
        CyclicBarrier start = new CyclicBarrier(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> firstBindingRace(firstId, start));
            var second = executor.submit(() -> firstBindingRace(secondId, start));
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
            Long owner = jdbc.queryForObject("select patient_id from patient_phone_binding where phone=?", Long.class, PHONE);
            assertThat(owner).isIn(firstId, secondId);
            assertThat(patients.findTop2ByPhone(PHONE)).hasSize(1);
            assertThat(patients.findTop2ByPhone(PHONE).get(0).getId()).isEqualTo(owner);
            assertThat(patients.count()).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    private int firstBindingRace(Long id, CyclicBarrier start) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            service.configureAccountCredentials(id,
                    new PatientAccountCredentialsRequest(null, "NewPassword9", "binding-token", "654321", PHONE));
            return 200;
        } catch (BusinessException conflict) {
            assertThat(conflict).hasMessage("手机号绑定状态异常，请联系管理员");
            return conflict.getCode();
        }
    }

    @Test
    void failedSmsLeavesUsernameAndPasswordLoginDisabled() {
        Long id = completedPhoneAccount(PHONE);
        String originalUsername = patients.findById(id).orElseThrow().getUsername();
        doThrow(new BusinessException("验证码与手机号不匹配")).when(captcha)
                .verify("credentials-token", "654321", PHONE);
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("my_patient", "Password8")))
                .hasMessage("验证码与手机号不匹配");
        Patient saved = patients.findById(id).orElseThrow();
        assertThat(saved.getUsername()).isEqualTo(originalUsername);
        assertThat(saved.isPasswordLoginEnabled()).isFalse();
    }

    @Test
    void passwordChangesNeedFreshSmsAndNeverRenameAnExistingUsername() {
        Long id = completedPhoneAccount(PHONE);
        service.configureAccountCredentials(id, credentials("my_patient", "Password8"));
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("renamed_patient", "Updated9")))
                .hasMessage("登录账号设置后不允许修改");
        service.configureAccountCredentials(id, credentials(null, "Updated9"));
        Patient saved = patients.findById(id).orElseThrow();
        assertThat(saved.getUsername()).isEqualTo("my_patient");
        assertThat(passwords.matches("Updated9", saved.getPasswordHash())).isTrue();
        assertThat(passwords.matches("Password8", saved.getPasswordHash())).isFalse();
        verify(captcha, times(2)).verify("credentials-token", "654321", PHONE);
    }

    @Test
    void invalidUsernamesWeakPasswordsAndOversizedUtf8NeverConsumeSms() {
        Long id = completedPhoneAccount(PHONE);
        reset(captcha);
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("1234", "Password8")))
                .hasMessageContaining("以字母开头");
        for (String password : List.of("short8", "12345678", "abcdefgh", "a1" + "x".repeat(63))) {
            assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("my_patient", password)))
                    .hasMessageContaining("8到64位");
        }
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("my_patient", "a1" + "中".repeat(24))))
                .hasMessageContaining("72字节");
        verifyNoInteractions(captcha);
    }

    @Test
    void disabledAccountAmbiguousPhoneAndAnotherBindingOwnerCannotChangePassword() {
        Long id = completedPhoneAccount(PHONE);
        Patient patient = patients.findById(id).orElseThrow();
        patient.setEnabled(false);
        patients.saveAndFlush(patient);
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("my_patient", "Password8")))
                .hasMessage("账号不可用");
        patient.setEnabled(true);
        patients.saveAndFlush(patient);
        Patient other = patients.saveAndFlush(new Patient("legacy_duplicate", passwords.encode("Password8"), "测试患者", PHONE));
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("my_patient", "Password8")))
                .hasMessageContaining("绑定多个账号");
        other.updateProfile("测试患者", 24, "女", "13900139000", null, null, null);
        patients.saveAndFlush(other);
        jdbc.update("update patient_phone_binding set patient_id=? where phone=?", other.getId(), PHONE);
        assertThatThrownBy(() -> service.configureAccountCredentials(id, credentials("my_patient", "Password8")))
                .hasMessage("手机号绑定状态异常，请联系管理员");
        assertThat(patients.findById(id).orElseThrow().isPasswordLoginEnabled()).isFalse();
    }

    @Test
    void administrativePasswordChangeEnablesPasswordLoginForPhoneAccount() {
        Long id = completedPhoneAccount(PHONE);
        Patient patient = patients.findById(id).orElseThrow();
        assertThat(patient.isPasswordLoginEnabled()).isFalse();
        var summary = admin.savePatient(adminPatient(id, patient.getUsername(), PHONE)).data();
        assertThat(summary.passwordLoginEnabled()).isTrue();
        assertThat(service.login(new PatientLoginRequest(patient.getUsername(), "safe-password", "", "", false, null))
                .patient().patientId()).isEqualTo(id);
    }

    @Test
    void concurrentDifferentAccountsCannotClaimSameLoginUsername() throws Exception {
        Long firstId = completedPhoneAccount(PHONE);
        Long secondId = completedPhoneAccount("13900139000");
        CyclicBarrier start = new CyclicBarrier(2);
        doAnswer(i -> { start.await(5, TimeUnit.SECONDS); return null; })
                .when(captcha).verify(eq("credentials-token"), eq("654321"), anyString());
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> credentialRace(firstId));
            var second = executor.submit(() -> credentialRace(secondId));
            var results = List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertThat(results).containsExactlyInAnyOrder(200, 409);
            assertThat(patients.findByUsername("shared_patient")).isPresent();
            assertThat(patients.findAll().stream().filter(Patient::isPasswordLoginEnabled).count()).isEqualTo(1);
            assertThat(patients.count()).isEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    private int credentialRace(Long id) {
        try {
            service.configureAccountCredentials(id, credentials("shared_patient", "Password8"));
            return 200;
        } catch (BusinessException conflict) {
            assertThat(conflict).hasMessageContaining("账号已被使用");
            return conflict.getCode();
        }
    }

    @Configuration
    @EnableAutoConfiguration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = PatientRepository.class)
    @EntityScan(basePackageClasses = {Patient.class, PatientPhoneBinding.class})
    static class DatabaseConfig {
        @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(4); }
        @Bean PatientAuthService patientAuthService(PatientRepository patients, PatientPhoneBindingRepository bindings,
                PasswordEncoder passwords, CaptchaService captcha, JwtTokenService tokens, RbacService rbac) {
            return new PatientAuthService(patients, bindings, passwords, captcha, tokens, rbac);
        }
        @Bean InternalAdminAuthController internalAdminAuthController(PatientRepository patients,
                PatientPhoneBindingRepository bindings, PasswordEncoder passwords, RbacService rbac) {
            return new InternalAdminAuthController(patients, bindings, mock(DoctorAccountRepository.class),
                    mock(DoctorRepository.class), mock(AdminAccountRepository.class), passwords, rbac,
                    mock(RbacRoleRepository.class), mock(StudentAccountQuery.class));
        }
    }
}
