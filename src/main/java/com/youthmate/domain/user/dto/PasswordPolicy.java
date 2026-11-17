package com.youthmate.domain.user.dto;

final class PasswordPolicy {

    // ASCII만 허용해서 BCrypt 72바이트 제한에 걸리지 않음
    static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d])[\\x21-\\x7E]{8,20}$";
    static final String MESSAGE = "비밀번호는 영문·숫자·특수문자를 모두 포함한 8~20자여야 합니다.";

    private PasswordPolicy() {
    }
}
