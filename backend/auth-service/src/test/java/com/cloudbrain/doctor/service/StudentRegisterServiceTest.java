package com.cloudbrain.doctor.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.StudentRegisterRequest;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StudentRegisterServiceTest {

    private final DoctorAccountRepository accounts = mock(DoctorAccountRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final StudentRegisterService service = new StudentRegisterService(accounts, encoder, jdbc);

    private void inviteValid(boolean valid) {
        when(jdbc.queryForList(anyString(), eq(Long.class), anyString())).thenReturn(valid ? List.of(9L) : List.of());
        when(jdbc.update(anyString(), eq(9L))).thenReturn(1);
    }

    @Test
    void roleFieldInRequestIsIgnoredAndAccountIsStudent() throws Exception {
        inviteValid(true);
        // A crafted body with role fields: Spring's ObjectMapper ignores unknown properties, as here.
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        StudentRegisterRequest request = mapper.readValue(
                "{\"username\":\"S01\",\"password\":\"secret1\",\"inviteCode\":\"abcde-fghjk\",\"roleId\":\"exam\",\"roleName\":\"检查医生\"}",
                StudentRegisterRequest.class);

        assertThat(service.register(request)).isEqualTo("S01");

        ArgumentCaptor<DoctorAccount> saved = ArgumentCaptor.forClass(DoctorAccount.class);
        verify(accounts).save(saved.capture());
        assertThat(saved.getValue().getRoleId()).isEqualTo("student");
        assertThat(saved.getValue().getName()).isEqualTo("S01");
        assertThat(saved.getValue().getTrainingInviteId()).isEqualTo(9L);
        assertThat(encoder.matches("secret1", saved.getValue().getPasswordHash())).isTrue();
        verify(jdbc).queryForList(anyString(), eq(Long.class), eq(StudentRegisterService.inviteHash("ABCDEFGHJK")));
        verify(jdbc).update(contains("used_count = used_count + 1"), eq(9L));
    }

    @Test
    void disabledExpiredOrFullInviteGivesOneMessage() {
        inviteValid(false);
        assertThatThrownBy(() -> service.register(new StudentRegisterRequest("S02", "secret1", "WRONG")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(StudentRegisterService.INVALID_INVITE);
        verify(accounts, never()).save(any());
        // Without a valid invite the username is never looked up, so it cannot be probed.
        verify(accounts, never()).existsByUsername(any());
    }

    @Test
    void lostRaceOnLastSeatIsRejectedWithSameMessage() {
        when(jdbc.queryForList(anyString(), eq(Long.class), anyString())).thenReturn(List.of(9L));
        when(jdbc.update(anyString(), eq(9L))).thenReturn(0);
        assertThatThrownBy(() -> service.register(new StudentRegisterRequest("S03", "secret1", "CODE")))
                .hasMessage(StudentRegisterService.INVALID_INVITE);
        verify(accounts, never()).save(any());
    }

    @Test
    void usernameAlreadyShownAsAnotherStudentsDisplayIdIsRejected() {
        inviteValid(true);
        when(jdbc.queryForObject(contains("lower(name)"), eq(Long.class), eq("S09"))).thenReturn(1L);
        assertThatThrownBy(() -> service.register(new StudentRegisterRequest("S09", "secret1", "CODE")))
                .hasMessageContaining("已被使用");
        verify(accounts, never()).save(any());
        verify(jdbc, never()).update(anyString(), eq(9L));
    }

    @Test
    void duplicateUsernameIsRejected() {
        inviteValid(true);
        when(accounts.existsByUsername("S01")).thenReturn(true);
        assertThatThrownBy(() -> service.register(new StudentRegisterRequest("S01", "secret1", "CODE")))
                .hasMessageContaining("已注册");
        verify(jdbc, never()).update(anyString(), eq(9L));
        verify(accounts, never()).save(any());
    }

    @Test
    void acceptsNamedAnonymousLoginInsteadOfParticipantNumber() {
        inviteValid(true);
        StudentRegisterRequest request = new StudentRegisterRequest("team-blue", "secret1", "CODE");

        assertThat(service.register(request)).isEqualTo("team-blue");

        ArgumentCaptor<DoctorAccount> saved = ArgumentCaptor.forClass(DoctorAccount.class);
        verify(accounts).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("team-blue");
        assertThat(saved.getValue().getName()).isEqualTo("team-blue");
        assertThat(saved.getValue().getRoleId()).isEqualTo("student");
    }

    @Test
    void rateLimiterAllowsFivePerMinutePerIp() {
        StudentRegisterRateLimiter limiter = new StudentRegisterRateLimiter();
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("1.2.3.4", 1000L + i)).isTrue();
        }
        assertThat(limiter.tryAcquire("1.2.3.4", 2000L)).isFalse();
        assertThat(limiter.tryAcquire("5.6.7.8", 2000L)).isTrue();
        assertThat(limiter.tryAcquire("1.2.3.4", 61_000L)).isTrue();
    }
}
