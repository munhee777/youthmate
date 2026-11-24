package com.youthmate.domain.application.draft;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApplicantFieldsTest {

    @Test
    void 소득은_1천만_원_단위_구간으로_바꾼다() {
        assertThat(ApplicantFields.incomeBand(0)).isEqualTo("1,000만 원 미만");
        assertThat(ApplicantFields.incomeBand(9_999_999)).isEqualTo("1,000만 원 미만");
        assertThat(ApplicantFields.incomeBand(28_000_000)).isEqualTo("2,000만~3,000만 원");
        assertThat(ApplicantFields.incomeBand(30_000_000)).isEqualTo("3,000만~4,000만 원");
        assertThat(ApplicantFields.incomeBand(125_000_000)).isEqualTo("12,000만~13,000만 원");
    }
}
