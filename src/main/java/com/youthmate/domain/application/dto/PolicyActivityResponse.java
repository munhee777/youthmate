package com.youthmate.domain.application.dto;

// 정책 상세에서 관심 저장·신청 버튼 상태를 정하는 데 쓴다
public record PolicyActivityResponse(boolean saved, Long activeApplicationId) {
}
