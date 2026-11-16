package com.youthmate.global.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** API 에러 코드. ProblemDetail의 code 속성으로 내려가며 프런트는 이 값으로 화면 메시지를 고른다. */
@Getter
public enum ErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다."),
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    INVALID_EMAIL_TOKEN(HttpStatus.BAD_REQUEST, "유효하지 않거나 이미 사용된 인증 링크입니다."),
    EXPIRED_EMAIL_TOKEN(HttpStatus.BAD_REQUEST, "인증 링크가 만료되었습니다. 인증 메일을 다시 요청하세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }
}
