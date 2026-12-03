package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.collect.BokjiroXml.Entry;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// 한국사회보장정보원 복지서비스 API: 중앙부처(data.go.kr 15090532), 지자체(15108347)
@Component
public class BokjiroClient {

    public enum Kind {
        CENTRAL("NationalWelfareInformationsV001", "NationalWelfarelistV001", "NationalWelfaredetailedV001"),
        LOCAL("LocalGovernmentWelfareInformations", "LcgvWelfarelist", "LcgvWelfaredetailed");

        private final String service;
        private final String listOperation;
        private final String detailOperation;

        Kind(String service, String listOperation, String detailOperation) {
            this.service = service;
            this.listOperation = listOperation;
            this.detailOperation = detailOperation;
        }
    }

    private final RestClient restClient;
    private final BokjiroProperties properties;

    public BokjiroClient(BokjiroProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.timeout());
        requestFactory.setReadTimeout(properties.timeout());
        this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
        this.properties = properties;
    }

    /** 서비스명에 keyword가 든 서비스 목록 */
    public Page list(Kind kind, String keyword, int page, int perPage) {
        Map<String, String> params = new LinkedHashMap<>();
        if (kind == Kind.CENTRAL) {
            params.put("callTp", "L");
        }
        params.put("pageNo", String.valueOf(page));
        params.put("numOfRows", String.valueOf(perPage));
        params.put("srchKeyCode", "001");
        params.put("searchWrd", keyword);
        Entry root = get(kind, kind.listOperation, params);
        return new Page(Integer.parseInt(root.get("totalCount")), root.list("servList"));
    }

    public Entry detail(Kind kind, String servId) {
        Map<String, String> params = new LinkedHashMap<>();
        if (kind == Kind.CENTRAL) {
            params.put("callTp", "D");
        }
        params.put("servId", servId);
        return get(kind, kind.detailOperation, params);
    }

    private Entry get(Kind kind, String operation, Map<String, String> params) {
        if (properties.serviceKey() == null || properties.serviceKey().isBlank()) {
            throw new IllegalStateException("youthmate.bokjiro.service-key(정부24 키)가 설정되지 않았습니다.");
        }
        byte[] body;
        try {
            // 키를 URI 변수로 넘겨야 +, /, = 같은 문자가 인코딩된다
            body = restClient.get()
                    .uri(builder -> {
                        builder.path("/" + kind.service + "/" + operation).queryParam("serviceKey", "{key}");
                        params.forEach(builder::queryParam);
                        return builder.build(properties.serviceKey());
                    })
                    .retrieve()
                    .body(byte[].class);
        } catch (RestClientException e) {
            // 예외 메시지에 인증키가 담긴 URL이 들어가므로 원래 메시지와 원인을 남기지 않는다
            throw new IllegalStateException("복지로 호출 실패(" + operation + "): " + e.getClass().getSimpleName());
        }
        Entry root = BokjiroXml.parse(new String(body, StandardCharsets.UTF_8));
        if (!"0".equals(root.get("resultCode"))) {
            throw new IllegalStateException("복지로 응답 오류(" + operation + "): " + root.get("resultCode"));
        }
        return root;
    }

    public record Page(int totalCount, List<Entry> items) {
    }
}
