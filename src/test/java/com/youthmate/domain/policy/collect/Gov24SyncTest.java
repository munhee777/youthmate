package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

import com.youthmate.domain.policy.collect.Gov24SyncService.SyncResult;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest
@Transactional
class Gov24SyncTest {

    private static final String SAME_TITLE = "테스트 청년 일자리 지원 zz1";

    @Autowired Gov24SyncService syncService;
    @Autowired CollectedPolicyWriter writer;
    @Autowired Gov24PolicyMapper mapper;
    @Autowired PolicyQueryService policyQueryService;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired EntityManager entityManager;
    @MockitoBean Gov24Client client;

    private long youthCenterPolicyId;

    @BeforeEach
    void setUp() {
        // 실제 수집본이 오래되어 함께 보관되는 일이 없도록(테스트 트랜잭션이라 롤백됨)
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() WHERE source_code IN ('YOUTH_CENTER', 'GOV24')");
        // 온통청년이 먼저 만든 정책(기관명은 부서까지 적는다)
        ObjectNode list = service("test-yc-1", SAME_TITLE, "경기도 고양시 일자리정책과");
        PolicySnapshot snapshot = mapper.map(new Gov24PolicyMapper.Service(list, null, conditions("test-yc-1", 19, 39)),
                Map.of(), null);
        writer.upsert(SourceCode.YOUTH_CENTER, snapshot, "{}", Map.of(), Instant.now(), null);
        youthCenterPolicyId = jdbc.queryForObject(
                "SELECT policy_id FROM policy_sources WHERE external_policy_id = 'test-yc-1'", Long.class);
    }

    @Test
    void 제목과_기관이_같으면_출처만_연결하고_나머지_청년_서비스는_새_정책으로_만든다() {
        serve(List.of(
                        service("test-gov-1", SAME_TITLE, "경기도 고양시"),
                        service("test-gov-2", "테스트 청년 월세 지원 zz2", "경기도 고양시"),
                        service("test-gov-3", "테스트 어르신 돌봄 zz3", "경기도 고양시")),
                List.of(conditions("test-gov-1", 19, 39), conditions("test-gov-2", 19, 39),
                        conditions("test-gov-3", 65, 120)));

        SyncResult first = syncService.sync();

        assertThat(first).isEqualTo(new SyncResult(3, 2, 1, 0, 0, 1, 0, true, 0));
        assertThat(count("SELECT count(*) FROM policy_versions WHERE policy_id = " + youthCenterPolicyId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM policy_sources WHERE external_policy_id = 'test-gov-3'")).isZero();
        entityManager.flush();
        assertThat(policyQueryService.getDetail(youthCenterPolicyId).sources())
                .extracting(s -> s.sourceCode() + ":" + s.primarySource())
                .containsExactly("YOUTH_CENTER:true", "GOV24:false");

        // 다시 받아도 연결된 출처는 버전을 만들지 않는다
        assertThat(syncService.sync()).isEqualTo(new SyncResult(3, 2, 0, 0, 1, 1, 0, true, 0));
    }

    @Test
    void 정부24에서_사라지면_정부24가_만든_정책만_보관하고_연결된_온통청년_정책은_그대로_둔다() {
        serve(List.of(service("test-gov-1", SAME_TITLE, "경기도 고양시"),
                        service("test-gov-2", "테스트 청년 월세 지원 zz2", "경기도 고양시")),
                List.of(conditions("test-gov-1", 19, 39), conditions("test-gov-2", 19, 39)));
        syncService.sync();
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() - interval '4 days' "
                + "WHERE external_policy_id LIKE 'test-gov-%'");

        serve(List.of(), List.of());
        SyncResult second = syncService.sync();

        assertThat(second.archived()).isEqualTo(1);
        entityManager.flush();
        entityManager.clear();
        assertThat(count("""
                SELECT count(*) FROM policies p JOIN policy_sources s ON s.policy_id = p.id
                WHERE s.external_policy_id = 'test-gov-2' AND p.archived_at IS NOT NULL""")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM policies WHERE archived_at IS NULL AND id = " + youthCenterPolicyId))
                .isEqualTo(1);
    }

    @Test
    void 자격_조건을_덜_받으면_빠진_서비스는_저장하지_않고_기존_정책도_보관하지_않는다() {
        List<ObjectNode> services = List.of(service("test-gov-2", "테스트 청년 월세 지원 zz2", "경기도 고양시"),
                service("test-gov-4", "테스트 청년 교통비 지원 zz4", "경기도 고양시"));
        serve(services, List.of(conditions("test-gov-2", 19, 39), conditions("test-gov-4", 19, 39)));
        syncService.sync();
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() - interval '4 days' "
                + "WHERE external_policy_id = 'test-gov-4'");

        given(client.fetch(eq("supportConditions"), eq(1), anyInt()))
                .willReturn(new Gov24Client.Page(2, List.of(conditions("test-gov-2", 19, 39))));
        given(client.fetch(eq("supportConditions"), eq(2), anyInt())).willReturn(new Gov24Client.Page(2, List.of()));

        assertThat(syncService.sync()).isEqualTo(new SyncResult(2, 1, 0, 0, 1, 0, 1, false, 0));
        assertThat(count("""
                SELECT count(*) FROM policy_versions v JOIN policy_sources s ON s.policy_id = v.policy_id
                WHERE s.external_policy_id = 'test-gov-4'""")).isEqualTo(1);
    }

    @Test
    void 연결된_출처의_나이가_2살_이상_다르면_충돌로_표시하고_같아지면_끈다() {
        serve(List.of(service("test-gov-1", SAME_TITLE, "경기도 고양시")), List.of(conditions("test-gov-1", 19, 40)));
        syncService.sync();
        assertThat(ageConflict()).isFalse();

        serve(List.of(service("test-gov-1", SAME_TITLE, "경기도 고양시")), List.of(conditions("test-gov-1", 19, 34)));
        syncService.sync();
        entityManager.flush();
        assertThat(ageConflict()).isTrue();
        assertThat(policyQueryService.getDetail(youthCenterPolicyId).sources())
                .extracting(s -> s.sourceCode() + ":" + s.ageConflict() + ":" + s.periodConflict())
                .containsExactly("YOUTH_CENTER:false:false", "GOV24:true:false");
        assertThat(count("SELECT count(*) FROM policy_versions WHERE policy_id = " + youthCenterPolicyId)).isEqualTo(1);

        serve(List.of(service("test-gov-1", SAME_TITLE, "경기도 고양시")), List.of(conditions("test-gov-1", 19, 39)));
        syncService.sync();
        entityManager.flush();
        assertThat(ageConflict()).isFalse();
    }

    @Test
    void 정부24에서_사라진_연결_출처의_충돌_표시는_끈다() {
        serve(List.of(service("test-gov-1", SAME_TITLE, "경기도 고양시")), List.of(conditions("test-gov-1", 19, 34)));
        syncService.sync();
        entityManager.flush();
        assertThat(ageConflict()).isTrue();
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() - interval '4 days' "
                + "WHERE external_policy_id = 'test-gov-1'");
        entityManager.clear();

        serve(List.of(), List.of());
        syncService.sync();

        assertThat(ageConflict()).isFalse();
    }

    private boolean ageConflict() {
        entityManager.flush();
        return jdbc.queryForObject(
                "SELECT age_conflict FROM policy_sources WHERE external_policy_id = 'test-gov-1'", Boolean.class);
    }

    private void serve(List<ObjectNode> services, List<ObjectNode> conditions) {
        given(client.fetch(eq("serviceList"), anyInt(), anyInt()))
                .willReturn(new Gov24Client.Page(services.size(), List.<JsonNode>copyOf(services)));
        given(client.fetch(eq("serviceDetail"), anyInt(), anyInt())).willReturn(new Gov24Client.Page(0, List.of()));
        given(client.fetch(eq("supportConditions"), anyInt(), anyInt()))
                .willReturn(new Gov24Client.Page(conditions.size(), List.<JsonNode>copyOf(conditions)));
    }

    private ObjectNode service(String id, String title, String agency) {
        return json.createObjectNode().put("서비스ID", id).put("서비스명", title).put("지원대상", "고양시 거주자")
                .put("소관기관유형", "시군구").put("소관기관명", agency).put("신청기한", "상시신청")
                .put("상세조회URL", "https://plus.gov.kr/" + id);
    }

    private ObjectNode conditions(String id, int start, int end) {
        return json.createObjectNode().put("서비스ID", id).put("JA0110", start).put("JA0111", end);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
