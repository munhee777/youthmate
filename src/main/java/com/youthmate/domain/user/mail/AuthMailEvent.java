package com.youthmate.domain.user.mail;

public sealed interface AuthMailEvent {

    String email();

    record Verification(String email, String rawToken) implements AuthMailEvent {
    }

    record AlreadyRegistered(String email) implements AuthMailEvent {
    }

    record PasswordReset(String email, String rawToken) implements AuthMailEvent {
    }

    record PasswordChanged(String email) implements AuthMailEvent {
    }
}
