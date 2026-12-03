package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.youthmate.domain.policy.collect.BokjiroClient.Kind;
import com.youthmate.domain.policy.collect.BokjiroSyncService.SyncResult;
import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.service.PolicyQueryService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest
@Transactional
class BokjiroSyncTest {

    private static final String SAME_TITLE = "테스트 청년 복지 지원 zz1";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired BokjiroSyncService syncService;
    @Autowired CollectedPolicyWriter writer;
    @Autowired Gov24PolicyMapper gov24Mapper;
    @Autowired PolicyQueryService policyQueryService;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @MockitoBean BokjiroClient client;

    private long existingPolicyId;

    @BeforeEach
    void setUp() {
        // 실제 수집본이 오래되어 함께 보관되는 일이 없도록(테스트 트랜잭션이라 롤백됨)
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() "
                + "WHERE source_code IN ('YOUTH_CENTER', 'GOV24', 'BOKJIRO')");
        ObjectNode list = JSON.createObjectNode().put("서비스ID", "test-yc-1").put("서비스명", SAME_TITLE)
                .put("지원대상", "수원시 청년").put("소관기관유형", "시군구").put("소관기관명", "경기도 수원시 도시재생과")
                .put("신청기한", "상시신청").put("상세조회URL", "https://plus.gov.kr/test-yc-1");
        PolicySnapshot snapshot = gov24Mapper.map(new Gov24PolicyMapper.Service(list, null,
                JSON.createObjectNode().put("서비스ID", "test-yc-1").put("JA0110", 19).put("JA0111", 39)), Map.of(), null);
        writer.upsert(SourceCode.YOUTH_CENTER, snapshot, "{}", Map.of(), Instant.now(), null);
        existingPolicyId = jdbc.queryForObject(
                "SELECT policy_id FROM policy_sources WHERE external_policy_id = 'test-yc-1'", Long.class);
    }

    @Test
    void 청년_이름만_수집하고_같은_제목과_지역의_기존_정책에는_출처만_붙인다() {
        serveLocal(List.of(
                item("test-bok-1", SAME_TITLE),
                item("test-bok-2", "테스트 청년 월세 지원 zz2"),
                item("test-bok-3", "테스트 어르신 돌봄 zz3")));

        SyncResult first = syncService.sync();

        assertThat(first).isEqualTo(new SyncResult(3, 2, 1, 0, 0, 1, 0, true, 0));
        assertThat(count("SELECT count(*) FROM policy_versions WHERE policy_id = " + existingPolicyId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM policy_sources WHERE external_policy_id = 'test-bok-3'")).isZero();
        entityManager.flush();
        assertThat(policyQueryService.getDetail(existingPolicyId).sources())
                .extracting(s -> s.sourceCode() + ":" + s.primarySource())
                .containsExactly("YOUTH_CENTER:true", "BOKJIRO:false");

        // 다시 받아도 새 버전이 생기지 않는다
        assertThat(syncService.sync()).isEqualTo(new SyncResult(3, 2, 0, 0, 1, 1, 0, true, 0));
    }

    @Test
    void 기관이_다르면_제목이_같아도_합치지_않고_새_정책으로_만든다() {
        serveLocal(List.of(item("test-bok-1", SAME_TITLE).put("sggNm", "성남시")));

        assertThat(syncService.sync().created()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM policy_sources WHERE policy_id = " + existingPolicyId)).isEqualTo(1);
    }

    private void serveLocal(List<ObjectNode> items) {
        given(client.list(eq(Kind.CENTRAL), anyString(), anyInt(), anyInt()))
                .willReturn(new BokjiroClient.Page(0, List.of()));
        given(client.list(eq(Kind.LOCAL), anyString(), anyInt(), anyInt()))
                .willReturn(new BokjiroClient.Page(items.size(), items.stream().map(BokjiroSyncTest::toEntry).toList()));
        for (ObjectNode item : items) {
            given(client.detail(eq(Kind.LOCAL), eq(item.get("servId").asString())))
                    .willReturn(toEntry(item.deepCopy().put("sprtTrgtCn", "수원시 청년")));
        }
    }

    private static ObjectNode item(String id, String title) {
        return JSON.createObjectNode().put("servId", id).put("servNm", title).put("ctpvNm", "경기도")
                .put("sggNm", "수원시").put("bizChrDeptNm", "경기도 수원시 도시재생과")
                .put("servDtlLink", "https://www.bokjiro.go.kr/" + id);
    }

    private static BokjiroXml.Entry toEntry(ObjectNode node) {
        StringBuilder xml = new StringBuilder("<r>");
        node.propertyStream().forEach(e -> xml.append('<').append(e.getKey()).append('>')
                .append(e.getValue().asString().replace("&", "&amp;")).append("</").append(e.getKey()).append('>'));
        return BokjiroXml.parse(xml.append("</r>").toString());
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
