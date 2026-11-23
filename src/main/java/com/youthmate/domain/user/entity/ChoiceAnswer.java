package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.ProfileInputStatus;

public record ChoiceAnswer<E extends Enum<E>>(ProfileInputStatus status, E value) {

    public static <E extends Enum<E>> ChoiceAnswer<E> notAnswered() {
        return new ChoiceAnswer<>(ProfileInputStatus.NOT_ANSWERED, null);
    }

    public boolean isConsistent() {
        return status == ProfileInputStatus.PROVIDED ? value != null : value == null;
    }
}
