package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.EmploymentExtra;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import java.util.Set;

// PROVIDED면 답한 것이고 values가 비면 "해당 없음". 그 밖의 상태에서는 values가 비어야 한다
public record ExtrasAnswer(ProfileInputStatus status, Set<EmploymentExtra> values) {

    public ExtrasAnswer {
        values = values == null ? Set.of() : Set.copyOf(values);
    }

    public static ExtrasAnswer notAnswered() {
        return new ExtrasAnswer(ProfileInputStatus.NOT_ANSWERED, Set.of());
    }

    public boolean isConsistent() {
        return status == ProfileInputStatus.PROVIDED || values.isEmpty();
    }
}
