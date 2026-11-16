package com.youthmate.domain.user.mail;

/** 회원가입·인증 흐름에서 보낼 메일. 트랜잭션 커밋 후 AuthMailSender가 비동기로 발송한다. */
public sealed interface AuthMailEvent {

    String email();

    /** 인증 링크 메일. rawToken은 메일에만 담고 DB·로그에는 남기지 않는다. */
    record Verification(String email, String rawToken) implements AuthMailEvent {
    }

    /** 이미 인증까지 끝난 이메일로 다시 가입을 시도했을 때의 안내 메일. */
    record AlreadyRegistered(String email) implements AuthMailEvent {
    }
}
