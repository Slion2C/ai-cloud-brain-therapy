package com.cloudbrain.admin.controller;

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/** The parser only reads what the official file contains; the codes here are format samples, not dictionary content. */
class AdminDiagnosisCodeControllerTest {

    @Test
    void readsCodeNameRowsSkippingHeaderBomAndBlankLines() throws Exception {
        String csv = "﻿编码,名称\nA00.000,示例甲\n\nB01.100x001,示例乙\nC02.000+D03.000,示例丙\n";
        var parsed = AdminDiagnosisCodeController.parse(csv.getBytes(StandardCharsets.UTF_8));
        assertThat(parsed.errors()).isEmpty();
        assertThat(parsed.rows()).extracting(AdminDiagnosisCodeController.Row::code).containsExactly("A00.000", "B01.100x001", "C02.000+D03.000");
        assertThat(parsed.rows().get(0).name()).isEqualTo("示例甲");
    }

    @Test
    void gbkFilesAreReadToo() throws Exception {
        var parsed = AdminDiagnosisCodeController.parse("A00.000\t示例甲\n".getBytes(Charset.forName("GBK")));
        assertThat(parsed.rows()).singleElement().extracting(AdminDiagnosisCodeController.Row::name).isEqualTo("示例甲");
    }

    @Test
    void badRowsAreReportedAndNothingIsTakenFromThem() throws Exception {
        var parsed = AdminDiagnosisCodeController.parse("code,name\nA00.000,示例甲\n123,无效\nA00.000,重复\nB01.000,\n".getBytes(StandardCharsets.UTF_8));
        assertThat(parsed.rows()).hasSize(1);
        assertThat(parsed.errors()).hasSize(3);
        assertThat(String.join("|", parsed.errors())).contains("第3行编码格式无效", "第4行编码重复", "第5行名称为空");
    }

    @Test
    void starterDictionaryParsesAsOfficialImportShape() throws Exception {
        byte[] csv = Objects.requireNonNull(getClass().getResourceAsStream("/diagnosis/icd10-cn-clinical-2.0-starter.csv")).readAllBytes();
        var parsed = AdminDiagnosisCodeController.parse(csv);
        assertThat(parsed.errors()).isEmpty();
        assertThat(parsed.rows()).hasSize(57);
        assertThat(parsed.rows()).extracting(AdminDiagnosisCodeController.Row::code).contains("I63.900", "I10.x00", "E11.900");
        assertThat(parsed.rows()).extracting(AdminDiagnosisCodeController.Row::name).contains("脑梗死", "2型糖尿病");
    }
}
