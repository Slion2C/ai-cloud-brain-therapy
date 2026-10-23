package com.cloudbrain.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖 BusinessException 构造、getCode、getMessage
 * 正常、异常、边界三种场景
 */
class BusinessExceptionTest {

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void singleArgConstructorDefaultsTo400() {
        BusinessException ex = new BusinessException("参数错误");

        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex.getMessage()).isEqualTo("参数错误");
    }

    @Test
    void twoArgConstructorWithCustomCode() {
        BusinessException ex = new BusinessException(401, "Token 无效");

        assertThat(ex.getCode()).isEqualTo(401);
        assertThat(ex.getMessage()).isEqualTo("Token 无效");
    }

    @Test
    void exceptionIsUnchecked() {
        BusinessException ex = new BusinessException("运行时异常");

        assertThat(ex).isInstanceOf(RuntimeException.class);
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void throwsAsExpected() {
        try {
            throw new BusinessException(403, "无权限");
        } catch (BusinessException e) {
            assertThat(e.getCode()).isEqualTo(403);
            assertThat(e.getMessage()).isEqualTo("无权限");
        }
    }

    @Test
    void catchAsRuntimeException() {
        try {
            throw new BusinessException(500, "服务器错误");
        } catch (RuntimeException e) {
            BusinessException be = (BusinessException) e;
            assertThat(be.getCode()).isEqualTo(500);
        }
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void nullMessage() {
        // 构造时传入 null 消息
        BusinessException ex = new BusinessException(400, null);

        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex.getMessage()).isNull();
    }

    @Test
    void emptyMessage() {
        BusinessException ex = new BusinessException(400, "");

        assertThat(ex.getCode()).isEqualTo(400);
        assertThat(ex.getMessage()).isEqualTo("");
    }

    @Test
    void negativeCode() {
        BusinessException ex = new BusinessException(-1, "未知错误码");

        assertThat(ex.getCode()).isEqualTo(-1);
        assertThat(ex.getMessage()).isEqualTo("未知错误码");
    }
}
