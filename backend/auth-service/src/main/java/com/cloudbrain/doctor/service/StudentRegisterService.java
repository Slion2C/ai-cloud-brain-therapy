package com.cloudbrain.doctor.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.StudentRegisterRequest;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * Self-registration for training students. The role is fixed server-side, and the invite is consumed with a
 * conditional UPDATE so concurrent registrations cannot exceed max_uses. Invite failures share one message.
 */
@Service
public class StudentRegisterService {

    public static final String INVALID_INVITE = "邀请码无效或已用完";

    private final DoctorAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    public StudentRegisterService(DoctorAccountRepository accounts, PasswordEncoder passwordEncoder, JdbcTemplate jdbc) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
    }

    @Transactional
    public String register(StudentRegisterRequest request) {
        String username = request.username().strip();
        // Invite first, so a caller without a valid code cannot probe which usernames exist.
        List<Long> ids = jdbc.queryForList(
                "select id from training_invite where code_hash = ? and enabled = 1 and expires_at > now(6) and used_count < max_uses for update",
                Long.class, inviteHash(request.inviteCode()));
        if (ids.isEmpty()) {
            throw new BusinessException(400, INVALID_INVITE);
        }
        if (accounts.existsByUsername(username)) {
            throw new BusinessException(400, "该匿名登录账号已注册，请直接登录或换一个");
        }
        // name starts as the learning nickname. A different account may already show the same nickname.
        Long shown = jdbc.queryForObject("select count(*) from doctor_account where role_id = 'student' and lower(name) = lower(?)", Long.class, username);
        if (shown != null && shown > 0) {
            throw new BusinessException(400, "该匿名登录账号已被使用，请换一个");
        }
        Long inviteId = ids.get(0);
        int updated = jdbc.update("update training_invite set used_count = used_count + 1 where id = ? and used_count < max_uses", inviteId);
        if (updated != 1) {
            throw new BusinessException(400, INVALID_INVITE);
        }
        DoctorAccount account = new DoctorAccount(username, passwordEncoder.encode(request.password()), username,
                "student", "学生", "实训", null, null);
        account.setTrainingInviteId(inviteId);
        accounts.save(account);
        return username;
    }

    /** Must match TrainingService.inviteHash in inspection-service: ignore spaces and dashes, upper case. */
    static String inviteHash(String code) {
        String normalized = (code == null ? "" : code).replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
