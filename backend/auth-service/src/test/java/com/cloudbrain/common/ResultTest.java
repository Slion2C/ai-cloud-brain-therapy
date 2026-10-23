package com.cloudbrain.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JUnit 5 测试 — 覆盖 Result 泛型记录的 success/fail 工厂方法
 * 正常、异常、边界三种场景
 */
class ResultTest {

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void successWithNonNullData() {
        Result<String> result = Result.success("hello");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.message()).isEqualTo("success");
        assertThat(result.data()).isEqualTo("hello");
    }

    @Test
    void successWithNullData() {
        Result<String> result = Result.success(null);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.message()).isEqualTo("success");
        assertThat(result.data()).isNull();
    }

    @Test
    void successWithIntegerData() {
        Result<Integer> result = Result.success(42);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data()).isEqualTo(42);
    }

    // ──────────────────────────────────────────────
    // 异常场景（通过 fail 工厂表达业务失败）
    // ──────────────────────────────────────────────

    @Test
    void failWithCustomCode() {
        Result<String> result = Result.fail(401, "未授权");

        assertThat(result.code()).isEqualTo(401);
        assertThat(result.message()).isEqualTo("未授权");
        assertThat(result.data()).isNull();
    }

    @Test
    void failWithServerError() {
        Result<String> result = Result.fail(500, "服务器内部错误");

        assertThat(result.code()).isEqualTo(500);
        assertThat(result.message()).isEqualTo("服务器内部错误");
        assertThat(result.data()).isNull();
    }

    @Test
    void failWithForbidden() {
        Result<String> result = Result.fail(403, "无权限");

        assertThat(result.code()).isEqualTo(403);
        assertThat(result.message()).isEqualTo("无权限");
        assertThat(result.data()).isNull();
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void successWithEmptyStringData() {
        Result<String> result = Result.success("");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data()).isEqualTo("");
    }

    @Test
    void failWithEmptyMessage() {
        Result<String> result = Result.fail(400, "");

        assertThat(result.code()).isEqualTo(400);
        assertThat(result.message()).isEqualTo("");
    }

    @Test
    void failWithZeroCode() {
        Result<String> result = Result.fail(0, "unknown");

        assertThat(result.code()).isEqualTo(0);
        assertThat(result.message()).isEqualTo("unknown");
    }
}
