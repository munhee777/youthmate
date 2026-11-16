package com.youthmate.global.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "youthmate.mail")
public record YouthmateMailProperties(String from) {
}
