package com.youthmate.global.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다."),
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    INVALID_EMAIL_TOKEN(HttpStatus.BAD_REQUEST, "유효하지 않거나 이미 사용된 링크입니다."),
    EXPIRED_EMAIL_TOKEN(HttpStatus.BAD_REQUEST, "링크가 만료되었습니다. 메일을 다시 요청하세요."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    // 401이 아니어야 프런트가 토큰 갱신·로그아웃으로 오해하지 않는다
    PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "비밀번호가 맞지 않습니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "이메일 인증이 필요합니다. 인증 메일을 다시 받을 수 있습니다."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인하세요."),
    REGION_NOT_FOUND(HttpStatus.NOT_FOUND, "지역을 찾을 수 없습니다."),
    INVALID_REGION(HttpStatus.BAD_REQUEST, "거주지는 시·군·구까지 선택해야 합니다."),
    UNDER_AGE(HttpStatus.BAD_REQUEST, "만 14세 이상만 이용할 수 있습니다."),
    INVALID_PROFILE_ANSWER(HttpStatus.BAD_REQUEST, "응답 상태와 입력값이 맞지 않습니다."),
    POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "정책을 찾을 수 없습니다."),
    PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "프로필을 먼저 입력해 주세요."),
    CONDITION_NOT_FOUND(HttpStatus.NOT_FOUND, "이 정책에서 답할 수 있는 조건을 찾을 수 없습니다."),
    CONDITION_ANSWER_NOT_STORABLE(HttpStatus.BAD_REQUEST, "이 조건에는 답을 저장할 수 없습니다."),
    APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "신청 기록을 찾을 수 없습니다."),
    APPLICATION_IN_PROGRESS(HttpStatus.CONFLICT, "이 정책에 진행 중인 신청이 이미 있습니다."),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "현재 상태에서 바꿀 수 없는 상태입니다."),
    INVALID_SUBMITTED_AT(HttpStatus.BAD_REQUEST, "제출 시각을 확인해 주세요. 제출함으로 바꿀 때 필요하며 미래 시각은 입력할 수 없습니다."),
    CHECKLIST_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "체크리스트 항목을 찾을 수 없습니다."),
    APPLICATION_FINISHED(HttpStatus.CONFLICT, "끝난 신청은 바꿀 수 없습니다."),
    AI_CONSENT_REQUIRED(HttpStatus.FORBIDDEN, "AI 기능을 쓰려면 개인정보 해외 전송에 동의해야 합니다."),
    DRAFT_NOT_FOUND(HttpStatus.NOT_FOUND, "초안 문항을 찾을 수 없습니다."),
    DRAFT_QUESTION_LIMIT(HttpStatus.BAD_REQUEST, "문항은 신청당 10개까지 추가할 수 있습니다."),
    DRAFT_NOT_CUSTOM(HttpStatus.BAD_REQUEST, "공통 문항은 지울 수 없습니다."),
    DRAFT_USER_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘 쓸 수 있는 초안 생성 횟수를 모두 썼습니다. 내일 다시 시도하세요."),
    DRAFT_SERVICE_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘은 초안 생성 요청이 많아 더 만들 수 없습니다. 내일 다시 시도하세요."),
    DRAFT_IN_PROGRESS(HttpStatus.CONFLICT, "이미 초안을 만들고 있습니다. 끝난 뒤 다시 시도하세요."),
    AI_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "AI 초안을 만들지 못했습니다. 잠시 후 다시 시도하세요."),
    AI_SEARCH_USER_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘 쓸 수 있는 AI 검색 횟수를 모두 썼습니다. 키워드 검색을 이용하세요."),
    AI_SEARCH_SERVICE_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "오늘은 AI 검색 요청이 많아 더 쓸 수 없습니다. 키워드 검색을 이용하세요."),
    AI_SEARCH_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "지금은 AI 검색을 쓸 수 없습니다. 키워드 검색을 이용하세요."),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많습니다. 잠시 후 다시 시도하세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "일시적인 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }
}
