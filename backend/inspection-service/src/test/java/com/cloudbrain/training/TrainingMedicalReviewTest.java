package com.cloudbrain.training;

import com.cloudbrain.training.TrainingMedicalReview.CaseReview;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingMedicalReviewTest {
    @Test
    void approvalGoesStaleOnlyWhenContentChanges() {
        String h = TrainingMedicalReview.sha256("题面|答案");
        assertThat(TrainingMedicalReview.status(null, null, h)).isEqualTo("UNREVIEWED");
        assertThat(TrainingMedicalReview.status("APPROVED", h, h)).isEqualTo("APPROVED");
        assertThat(TrainingMedicalReview.status("APPROVED", h, TrainingMedicalReview.sha256("题面|改过的答案"))).isEqualTo("STALE");
        // A request for changes stays open until someone reviews again.
        assertThat(TrainingMedicalReview.status("CHANGES_REQUESTED", h, "other")).isEqualTo("CHANGES_REQUESTED");
        assertThat(h).hasSize(64);
        assertThat(TrainingMedicalReview.preferredIndex(72, 4)).isEqualTo(0);
        assertThat(TrainingMedicalReview.preferredIndex(73, 4)).isEqualTo(1);
    }

    @Test
    void coverageCountsPublishedCasesAndListsEmptyTopics() {
        List<CaseReview> cases = List.of(
                c(1, "CLINICAL", "CARDIO", "PUBLISHED", "APPROVED"),
                c(2, "CLINICAL", "CARDIO", "PUBLISHED", "STALE"),
                c(3, "CLINICAL", "RESPIRATORY", "PUBLISHED", "UNREVIEWED"),
                c(4, "CLINICAL", "NEURO", "DRAFT", "APPROVED"));
        var cov = TrainingMedicalReview.coverage(cases);
        assertThat(cov.published()).isEqualTo(3);
        assertThat(cov.approved()).isEqualTo(1);
        assertThat(cov.rows()).extracting(r -> r.topic() + ":" + r.published() + "/" + r.approved())
                .containsExactly("CARDIO:2/1", "RESPIRATORY:1/0");
        // Drafts don't count, so NEURO is still reported as uncovered; gaps are per track.
        assertThat(cov.gaps()).extracting(TrainingMedicalReview.TrackGap::track).containsExactly("CLINICAL", "LAB");
        assertThat(cov.gaps().get(0).topics()).contains("神经", "消化").doesNotContain("心血管", "呼吸", "影像判读");
        assertThat(cov.gaps().get(1).topics()).contains("心血管", "呼吸");
    }

    private static CaseReview c(long id, String track, String topic, String caseStatus, String status) {
        return new CaseReview(id, "C" + id, "题" + id, "STAGED", track, topic, topic, caseStatus, status, null, null);
    }
}
