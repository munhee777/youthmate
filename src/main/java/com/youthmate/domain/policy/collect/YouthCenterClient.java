package com.youthmate.domain.policy.collect;

import java.util.List;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class YouthCenterClient {

    private final RestClient restClient;
    private final YouthCenterProperties properties;
    private final JsonMapper jsonMapper;

    public YouthCenterClient(YouthCenterProperties properties, JsonMapper jsonMapper) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.timeout());
        requestFactory.setReadTimeout(properties.timeout());
        this.restClient = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
        this.properties = properties;
        this.jsonMapper = jsonMapper;
    }

    public Page fetch(int pageNum) {
        if (properties.apiKey() == null || properties.apiKey().isBlank()) {
            throw new YouthCenterException("youthmate.youth-center.api-key가 설정되지 않았습니다.");
        }
        String body;
        try {
            body = restClient.get()
                    .uri(builder -> builder.path("/go/ythip/getPlcy")
                            .queryParam("apiKeyNm", properties.apiKey())
                            .queryParam("pageNum", pageNum)
                            .queryParam("pageSize", properties.pageSize())
                            .queryParam("rtnType", "json")
                            .build())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            // 예외 메시지에 인증키가 담긴 URL이 들어가므로 원래 메시지와 원인을 남기지 않는다
            throw new YouthCenterException("온통청년 호출 실패(page " + pageNum + "): " + e.getClass().getSimpleName());
        }
        JsonNode root = jsonMapper.readTree(body);
        if (!"200".equals(root.path("resultCode").asString())) {
            throw new YouthCenterException("온통청년 응답 오류(page " + pageNum + "): "
                    + root.path("resultCode").asString() + " " + root.path("resultMessage").asString());
        }
        JsonNode result = root.path("result");
        List<Item> items = result.path("youthPolicyList").valueStream()
                .map(this::toItem)
                .toList();
        return new Page(result.path("pagging").path("totCount").asInt(), items);
    }

    // 담당 공무원 실명은 기능에 필요 없어 원본에서도 지운다
    private Item toItem(JsonNode node) {
        ObjectNode raw = ((ObjectNode) node).deepCopy();
        raw.remove(List.of("sprvsnInstPicNm", "operInstPicNm"));
        return new Item(jsonMapper.treeToValue(node, YouthCenterPolicy.class), jsonMapper.writeValueAsString(raw));
    }

    public record Page(int totalCount, List<Item> items) {
    }

    public record Item(YouthCenterPolicy policy, String rawJson) {
    }
}
