package com.youthmate.domain.policy.structuring;

import static org.assertj.core.api.Assertions.assertThat;

import com.youthmate.domain.policy.collect.YouthCenterPolicy;
import com.youthmate.domain.policy.structuring.StructuringResult.Role;
import com.youthmate.domain.policy.structuring.StructuringValidator.CheckedCondition;
import com.youthmate.domain.policy.structuring.StructuringValidator.Outcome;
import com.youthmate.domain.policy.structuring.StructuringValidator.Validation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 유료 API를 부른다. AI_PILOT=true일 때만 실행되고 DB에는 쓰지 않는다
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "AI_PILOT", matches = "true")
class PolicyStructuringPilotTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Path OUT = Path.of("build/ai-pilot");
    private static final double INPUT_USD = 0.10, CACHED_USD = 0.01, OUTPUT_USD = 0.50;

    @Autowired
    PolicyStructuringClient client;

    record PolicyRun(StructuringInput input, StructuringResult raw, Validation validation,
            PolicyStructuringClient.TokenUsage usage, String error) {
    }

    @Test
    void 픽스처_100건을_구조화해_결과를_파일로_남긴다() throws Exception {
        JsonNode list = JSON.readTree(Path.of("src/test/resources/fixtures/youth-center-policies-100.json").toFile())
                .path("result").path("youthPolicyList");
        List<StructuringInput> inputs = list.valueStream()
                .map(n -> StructuringInput.from(JSON.treeToValue(n, YouthCenterPolicy.class)))
                .filter(StructuringInput::hasFreeText)
                .toList();

        List<PolicyRun> runs = new ArrayList<>();
        for (StructuringInput input : inputs) {
            try {
                var response = client.structure(input);
                runs.add(new PolicyRun(input, response.result(),
                        StructuringValidator.validate(input, response.result()), response.usage(), null));
            } catch (RuntimeException e) {
                String message = String.valueOf(e.getMessage());
                runs.add(new PolicyRun(input, null, null, null,
                        e.getClass().getSimpleName() + ": " + message.substring(0, Math.min(300, message.length()))));
                // 설정 오류면 같은 실패에 계속 돈을 쓰지 않는다
                if (runs.size() >= 3 && runs.stream().allMatch(r -> r.error() != null)) {
                    break;
                }
            }
        }

        Map<String, Object> summary = summarize(runs);
        Files.createDirectories(OUT);
        JSON.writerWithDefaultPrettyPrinter().writeValue(OUT.resolve("results.json").toFile(), runs);
        JSON.writerWithDefaultPrettyPrinter().writeValue(OUT.resolve("summary.json").toFile(), summary);
        System.out.println(JSON.writerWithDefaultPrettyPrinter().writeValueAsString(summary));

        assertThat(runs).anyMatch(r -> r.error() == null);
    }

    private static Map<String, Object> summarize(List<PolicyRun> runs) {
        List<PolicyRun> ok = runs.stream().filter(r -> r.error() == null).toList();
        long prompt = ok.stream().mapToLong(r -> r.usage().promptTokens()).sum();
        long cached = ok.stream().mapToLong(r -> r.usage().cachedPromptTokens()).sum();
        long completion = ok.stream().mapToLong(r -> r.usage().completionTokens()).sum();
        double cost = ((prompt - cached) * INPUT_USD + cached * CACHED_USD + completion * OUTPUT_USD) / 1_000_000;

        Map<String, Integer> outcomes = new TreeMap<>(), roles = new TreeMap<>(), categories = new TreeMap<>(),
                structured = new TreeMap<>();
        int docsAccepted = 0, docsRejected = 0, freed = 0;
        for (PolicyRun r : ok) {
            List<CheckedCondition> accepted = r.validation().conditions().stream()
                    .filter(c -> c.outcome() != Outcome.REJECTED).toList();
            r.validation().conditions().forEach(c -> outcomes.merge(c.outcome().name(), 1, Integer::sum));
            for (CheckedCondition c : accepted) {
                roles.merge(c.condition().role().name(), 1, Integer::sum);
                categories.merge(String.valueOf(c.condition().category()), 1, Integer::sum);
                if (c.outcome() == Outcome.STRUCTURED) {
                    structured.merge(c.condition().attribute().name(), 1, Integer::sum);
                }
            }
            // 줄글 조건이 모두 구조화되었거나 자격이 아닌 문장뿐이면, 줄글 때문에 생기던 확인 필요는 사라질 수 있다
            if (!accepted.isEmpty() && accepted.stream().allMatch(c -> c.outcome() == Outcome.STRUCTURED
                    || c.condition().role() == Role.PRIORITY || c.condition().role() == Role.INFO)) {
                freed++;
            }
            for (var d : r.validation().documents()) {
                if (d.accepted()) {
                    docsAccepted++;
                } else {
                    docsRejected++;
                }
            }
        }

        Map<String, Object> s = new LinkedHashMap<>();
        s.put("model", PolicyStructuringClient.MODEL);
        s.put("policiesCalled", runs.size());
        s.put("errors", runs.stream().filter(r -> r.error() != null).map(PolicyRun::error).toList());
        s.put("promptTokens", prompt);
        s.put("cachedPromptTokens", cached);
        s.put("completionTokens", completion);
        s.put("estimatedUsd", Math.round(cost * 10_000) / 10_000.0);
        s.put("conditionOutcomes", outcomes);
        s.put("acceptedByRole", roles);
        s.put("acceptedByCategory", categories);
        s.put("structuredByAttribute", structured);
        s.put("policiesFreeTextResolved", freed);
        s.put("documentsAccepted", docsAccepted);
        s.put("documentsRejected", docsRejected);
        return s;
    }
}
