package com.youthmate.domain.policy.structuring;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

@Component
public class PolicyStructuringClient {

    static final String MODEL = "gpt-6-luna";

    // 고정 지시문을 앞에 두어야 OpenAI 프롬프트 캐시가 적용된다
    static final String SYSTEM_PROMPT = """
            너는 한국 청년 정책 공고의 자격 조건 원문을 구조화하는 도우미다. 자격을 판정하지 않고, 원문을 조건 단위로 나누고 분류만 한다.

            규칙
            1. [추가 자격], [참여 제외 대상], [소득 조건] 원문을 의미 단위의 조건 하나씩으로 나눈다. 원문에 없는 조건을 만들지 않는다.
            2. excerpt에는 그 조건의 원문을 연속된 부분 그대로 복사한다. 요약·번역·맞춤법·띄어쓰기 수정 금지. 앞의 번호·기호(1), 가., ▲, ※, -)는 빼도 된다.
            3. role
               - REQUIREMENT: 신청 자격
               - EXCLUSION: 지원 제외 대상([참여 제외 대상]의 조건, 또는 "~는 제외"로 표현된 조건)
               - PRIORITY: 우대, 선발 순위, 가점. 자격이 아니다
               - INFO: 조건이 아닌 문장(참여 기관 소개, 문의처, 선정 후 의무사항, 일정 안내 등)
            4. category: 조건의 주제
               AGE 나이 / EMPLOYMENT 취업·재직·근로 형태 / INCOME_ANNUAL 원 단위 연소득 / INCOME_MEDIAN 중위소득 비율·건강보험료 등 기타 소득 기준 /
               ASSETS 재산·자동차 / RESIDENCE 거주지·주소·거주 기간 / HOUSEHOLD 가구 구성·혼인·자녀·세대주 / HOUSING 무주택·주택 소유·임차 /
               VULNERABLE_GROUP 수급자·차상위·장애인·한부모 등 취약계층 / ENROLLMENT 재학·휴학·졸업·학력·전공 / MILITARY 병역 /
               BUSINESS 창업·사업자 등록·업력·기업 규모 / FARMING 영농·농업경영체 / PARTICIPATION_HISTORY 과거 참여·중도 포기 /
               BENEFIT_OVERLAP 다른 지원과 중복 수혜 / ETC 그 밖
            5. attribute는 아래 경우에만 OTHER가 아닌 값을 쓴다. 조금이라도 애매하면 OTHER다. role이 REQUIREMENT가 아니면 항상 OTHER다.
               - AGE: 만 나이의 숫자 범위. 값은 세 단위 정수. "미만"은 1을 뺀 LTE(예: 40세 미만 → LTE 39)
               - EMPLOYMENT_STATUS: 취업 상태가 다음 코드로 빠짐없이 표현될 때만. operator IN, valueCodes에 EMPLOYED(재직), JOB_SEEKING(구직·미취업), STUDENT(학생), SELF_EMPLOYED(자영업) 중에서 고른다
               - PERSONAL_ANNUAL_INCOME / HOUSEHOLD_ANNUAL_INCOME: 원 단위 절대 금액의 연소득일 때만. 개인인지 가구인지 원문에 명확해야 한다. 값은 원 단위(예: 5천만원 → 50000000). 중위소득 비율·월소득·건강보험료·재산은 OTHER
               - HOUSEHOLD_SIZE: 가구원 수
            6. operator: attribute가 OTHER면 NONE. 그 밖에는 EQ, GTE, LTE, BETWEEN(value 이상 valueUpper 이하), IN. 쓰지 않는 value·valueUpper는 0, valueCodes는 빈 배열이다.
            7. documents: [제출 서류] 원문의 서류를 하나씩 나눈다. title은 짧은 서류명(원문 표현 유지), excerpt는 원문 그대로 복사한다. required는 모두 내야 하면 REQUIRED, 해당자만·선택이면 OPTIONAL, 알 수 없으면 UNKNOWN. "공고문 참조"처럼 서류가 아닌 문장은 넣지 않는다.
            8. 해당 원문이 없으면 conditions나 documents를 빈 배열로 둔다.
            """;

    private final ChatClient chatClient;

    public PolicyStructuringClient(ChatClient.Builder builder) {
        this.chatClient = builder
                .defaultSystem(SYSTEM_PROMPT)
                // 추론 토큰은 출력 요금으로 청구된다. 원문을 나누는 작업이라 낮게 둔다
                .defaultOptions(OpenAiChatOptions.builder().model(MODEL).reasoningEffort("low"))
                .build();
    }

    public Response structure(StructuringInput input) {
        var entity = chatClient.prompt()
                .user(input.toPrompt())
                .call()
                .responseEntity(StructuringResult.class, spec -> spec.useProviderStructuredOutput());
        Usage usage = entity.response().getMetadata().getUsage();
        return new Response(entity.entity(), new TokenUsage(
                nz(usage.getPromptTokens()), nz(usage.getCompletionTokens()), nz(usage.getCacheReadInputTokens())));
    }

    private static long nz(Number n) {
        return n == null ? 0 : n.longValue();
    }

    public record Response(StructuringResult result, TokenUsage usage) {
    }

    public record TokenUsage(long promptTokens, long completionTokens, long cachedPromptTokens) {
    }
}
