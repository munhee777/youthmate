package com.youthmate.domain.policy.collect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.youthmate.domain.policy.collect.YouthCenterClient.Item;
import com.youthmate.domain.policy.collect.YouthCenterClient.Page;
import com.youthmate.domain.policy.collect.YouthCenterSyncService.SyncResult;
import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.service.PolicyQueryService;
import jakarta.persistence.EntityManager;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
class YouthCenterSyncTest {

    // 테스트 정책의 버전 중 자기 정책의 온통청년 출처에 주 출처로 연결된 것
    private static final String PRIMARY_SOURCE_LINKS = """
            SELECT count(*) FROM policy_versions v
            JOIN policy_sources s ON s.policy_id = v.policy_id AND s.external_policy_id LIKE 'test-%'
            JOIN policy_version_sources pvs ON pvs.policy_version_id = v.id
                AND pvs.policy_source_id = s.id AND pvs.is_primary""";

    @Autowired YouthCenterSyncService syncService;
    @Autowired PolicyQueryService policyQueryService;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired EntityManager entityManager;
    @MockitoBean YouthCenterClient client;

    private List<ObjectNode> fixture;

    @BeforeEach
    void setUp() {
        fixture = new ArrayList<>();
        json.readTree(Path.of("src/test/resources/fixtures/youth-center-policies-100.json").toFile())
                .path("result").path("youthPolicyList").forEach(node -> fixture.add((ObjectNode) node));
        // 로컬 DB에 실제 수집본이 있어도 겹치지 않게 테스트 전용 외부 ID를 쓴다
        fixture.forEach(node -> node.put("plcyNo", "test-" + node.path("plcyNo").asString()));
        // 실제 수집본이 오래되어 함께 보관되는 일이 없도록(테스트 트랜잭션이라 롤백됨)
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() WHERE source_code = 'YOUTH_CENTER'");
    }

    @Test
    void 처음_수집하면_정책_버전_출처와_규칙을_만들고_다시_받으면_그대로_둔다() {
        serve(fixture);
        SyncResult first = syncService.sync();
        assertThat(first).isEqualTo(new SyncResult(100, 100, 100, 0, 0, 0, true, 0));
        assertThat(count("SELECT count(*) FROM policy_sources WHERE external_policy_id LIKE 'test-%'")).isEqualTo(100);
        assertThat(count("""
                SELECT count(*) FROM policy_sources
                WHERE external_policy_id LIKE 'test-%' AND jsonb_typeof(raw_payload) = 'object'
                  AND NOT raw_payload ? 'sprvsnInstPicNm' AND content_hash IS NOT NULL""")).isEqualTo(100);
        assertThat(count("""
                SELECT count(*) FROM eligibility_rule_groups g
                JOIN policy_versions v ON v.id = g.policy_version_id
                JOIN policy_sources s ON s.policy_id = v.policy_id AND s.external_policy_id LIKE 'test-%'
                WHERE g.parent_group_id IS NULL""")).isEqualTo(100);
        assertThat(count("""
                SELECT count(DISTINCT i.policy_version_id) FROM policy_checklist_items i
                JOIN policy_versions v ON v.id = i.policy_version_id
                JOIN policy_sources s ON s.policy_id = v.policy_id AND s.external_policy_id LIKE 'test-%'
                WHERE i.item_type = 'PROCEDURE'""")).isEqualTo(100);
        assertThat(count(PRIMARY_SOURCE_LINKS)).isEqualTo(100);
        long policyId = count("SELECT policy_id FROM policy_sources WHERE external_policy_id = '%s'"
                .formatted(fixture.get(0).path("plcyNo").asString()));
        assertThat(policyQueryService.getDetail(policyId).sources())
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.sourceCode()).isEqualTo(SourceCode.YOUTH_CENTER);
                    assertThat(s.primarySource()).isTrue();
                });

        serve(fixture);
        assertThat(syncService.sync()).isEqualTo(new SyncResult(100, 100, 0, 0, 100, 0, true, 0));
    }

    @Test
    void 분류는_정책에_저장하고_분류만_바뀌면_새_버전_없이_분류만_바꾼다() {
        serve(fixture);
        syncService.sync();
        assertThat(count("""
                SELECT count(*) FROM policy_categories c
                JOIN policy_sources s ON s.policy_id = c.policy_id AND s.external_policy_id LIKE 'test-%'""")).isEqualTo(100);

        String moved = fixture.get(0).path("plcyNo").asString();
        fixture.get(0).put("lclsfNm", "주거");
        serve(fixture);
        SyncResult second = syncService.sync();

        assertThat(second.versioned()).isZero();
        assertThat(jdbc.queryForList("""
                SELECT c.category_code FROM policy_categories c
                JOIN policy_sources s ON s.policy_id = c.policy_id WHERE s.external_policy_id = ?""",
                String.class, moved)).containsExactly("HOUSING");
    }

    @Test
    void 판단에_영향을_주는_값이_바뀌면_새_버전_설명만_바뀌면_유지() {
        serve(fixture);
        syncService.sync();
        String ageChanged = fixture.get(0).path("plcyNo").asString();
        fixture.get(0).put("sprtTrgtMaxAge", "29");
        fixture.get(1).put("plcyExplnCn", "설명 문구만 수정");

        serve(fixture);
        SyncResult second = syncService.sync();

        assertThat(second.versioned()).isEqualTo(1);
        assertThat(second.unchanged()).isEqualTo(99);
        assertThat(count("""
                SELECT max(v.version_no) FROM policy_versions v
                JOIN policy_sources s ON s.policy_id = v.policy_id
                WHERE s.external_policy_id = '%s'""".formatted(ageChanged))).isEqualTo(2);
        assertThat(count(PRIMARY_SOURCE_LINKS)).isEqualTo(101);
    }

    @Test
    void 전부_받은_동기화에서만_오래_안_보인_정책을_보관하고_다시_나타나면_되살린다() {
        serve(fixture);
        syncService.sync();
        String gone = fixture.get(0).path("plcyNo").asString();
        jdbc.update("UPDATE policy_sources SET last_checked_at = now() - interval '4 days' WHERE external_policy_id = ?", gone);
        List<ObjectNode> withoutFirst = fixture.subList(1, fixture.size());

        ObjectNode broken = fixture.get(1).deepCopy();
        broken.remove("plcyNo");
        List<ObjectNode> withFailure = new ArrayList<>(withoutFirst);
        withFailure.add(broken);
        serve(withFailure);
        SyncResult incomplete = syncService.sync();
        assertThat(incomplete.failed()).isEqualTo(1);
        assertThat(incomplete.complete()).isFalse();
        assertThat(archived(gone)).isFalse();

        serve(withoutFirst);
        assertThat(syncService.sync().archived()).isEqualTo(1);
        assertThat(archived(gone)).isTrue();

        serve(fixture);
        syncService.sync();
        assertThat(archived(gone)).isFalse();
    }

    @Test
    void 페이지_호출이_한_번_실패해도_다시_받아_끝까지_수집한다() {
        serve(fixture);
        Page second = client.fetch(2);
        given(client.fetch(2)).willThrow(new YouthCenterException("호출 실패(page 2): InternalServerError"))
                .willReturn(second);

        SyncResult result = syncService.sync();

        assertThat(result.fetched()).isEqualTo(100);
        assertThat(result.complete()).isTrue();
    }

    private void serve(List<ObjectNode> nodes) {
        int pageSize = 40;
        for (int page = 1; (page - 1) * pageSize < nodes.size(); page++) {
            List<Item> items = nodes.subList((page - 1) * pageSize, Math.min(page * pageSize, nodes.size())).stream()
                    .map(node -> new Item(json.treeToValue(node, YouthCenterPolicy.class), json.writeValueAsString(strip(node))))
                    .toList();
            given(client.fetch(page)).willReturn(new Page(nodes.size(), items));
        }
    }

    private static JsonNode strip(ObjectNode node) {
        ObjectNode copy = node.deepCopy();
        copy.remove(List.of("sprvsnInstPicNm", "operInstPicNm"));
        return copy;
    }

    // 테스트 트랜잭션 안에서는 JPA 변경이 아직 DB에 없으므로 JDBC로 읽기 전에 반영
    private boolean archived(String externalId) {
        entityManager.flush();
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT p.archived_at IS NOT NULL FROM policies p
                JOIN policy_sources s ON s.policy_id = p.id WHERE s.external_policy_id = ?""", Boolean.class, externalId));
    }

    private long count(String sql) {
        entityManager.flush();
        return jdbc.queryForObject(sql, Long.class);
    }
}
