package com.youthmate.domain.policy.collect;

import java.util.List;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 정부24 공공서비스(혜택) API(data.go.kr 15113968)
@Component
public class Gov24Client {

    private final RestClient restClient;
    private final Gov24Properties properties;
    private final JsonMapper jsonMapper;

    public Gov24Client(Gov24Properties properties, JsonMapper jsonMapper) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.timeout());
        requestFactory.setReadTimeout(properties.timeout());
        this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
        this.properties = properties;
        this.jsonMapper = jsonMapper;
    }

    /** path: serviceList, serviceDetail, supportConditions */
    public Page fetch(String path, int page, int perPage) {
        if (properties.serviceKey() == null || properties.serviceKey().isBlank()) {
            throw new IllegalStateException("youthmate.gov24.service-key가 설정되지 않았습니다.");
        }
        String body;
        try {
            // 키를 URI 변수로 넘겨야 +, /, = 같은 문자가 인코딩된다(쿼리에 그대로 쓰면 +가 공백이 됨)
            body = restClient.get()
                    .uri(builder -> builder.path("/gov24/v3/" + path)
                            .queryParam("page", page)
                            .queryParam("perPage", perPage)
                            .queryParam("serviceKey", "{key}")
                            .build(properties.serviceKey()))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            // 예외 메시지에 인증키가 담긴 URL이 들어가므로 원래 메시지와 원인을 남기지 않는다
            throw new IllegalStateException("정부24 호출 실패(" + path + " page " + page + "): " + e.getClass().getSimpleName());
        }
        JsonNode root = jsonMapper.readTree(body);
        return new Page(root.path("totalCount").asInt(), root.path("data").valueStream().toList());
    }

    public record Page(int totalCount, List<JsonNode> items) {
    }
}
