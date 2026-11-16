package com.youthmate.domain.user.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호: 8~20자, 영문·숫자·특수문자 각 1자 이상, 공백 없는 ASCII만.
 * ASCII만 허용하므로 BCrypt 72바이트 한도에 걸리지 않는다.
 */
public record SignupRequest(
        @NotBlank @Email @Size(max = 320)
        String email,

        @NotBlank
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d])[\\x21-\\x7E]{8,20}$",
                message = "비밀번호는 영문·숫자·특수문자를 모두 포함한 8~20자여야 합니다.")
        String password,

        @AssertTrue(message = "이용약관에 동의해야 합니다.")
        boolean termsAgreed,

        @AssertTrue(message = "개인정보 수집·이용에 동의해야 합니다.")
        boolean privacyAgreed) {
}
