package com.youthmate.domain.policy.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.openai.core.http.Headers;
import com.openai.errors.BadRequestException;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import com.youthmate.domain.policy.repository.PolicyRepository;
import com.youthmate.support.FakeEmbeddingModel;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Transactional
class PolicyEmbeddingSyncTest {

    private static final String MODEL = "test-embedding";

    @Autowired JdbcTemplate jdbc;
    @Autowired PolicyQueryMapper policyQueryMapper;
    @Autowired PolicyRepository policyRepository;
    @Autowired TransactionTemplate transaction;
    // 실제 OpenAI를 부르지 않는다
    final FakeEmbeddingModel fake = new FakeEmbeddingModel();

    @BeforeEach
    void setUp() {
        // 실제 수집된 정책은 이 테스트 트랜잭션 안에서만 보관 처리해 대상에서 뺀다(끝나면 되돌려진다)
        jdbc.update("UPDATE policies SET archived_at = now() WHERE archived_at IS NULL");
    }

    @Test
    void 처음에는_모든_정책을_보내고_다시_돌리면_보내지_않고_글이_바뀐_정책만_다시_보낸다() {
        long first = policy("청년 월세 지원", "무주택 청년에게 월세를 지원합니다");
        policy("청년 면접 수당", "면접 비용을 지원합니다");
        policy("청년 교통비", "교통비를 지원합니다");
        PolicyEmbeddingSyncService sync = service(true, 100, 100);

        assertThat(sync.sync()).isEqualTo(3);
        assertThat(fake.textCount()).isEqualTo(3);
        assertThat(fake.requests.getFirst()).anyMatch(t -> t.contains("부모와 따로 사는 청년"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM policy_embeddings e JOIN policies p ON p.id = e.policy_id "
                + "WHERE p.archived_at IS NULL AND e.model = ?", Long.class, MODEL)).isEqualTo(3);

        assertThat(sync.sync()).isZero();
        assertThat(fake.textCount()).isEqualTo(3);

        jdbc.update("UPDATE policy_versions SET description = '월세를 최대 12개월 지원합니다' WHERE policy_id = ?", first);
        assertThat(sync.sync()).isEqualTo(1);
        assertThat(fake.requests.getLast()).singleElement().asString().contains("최대 12개월");
    }

    @Test
    void 보관된_정책은_보내지_않는다() {
        policy("공개 정책", "설명");
        long archived = policy("보관 정책", "설명");
        jdbc.update("UPDATE policies SET archived_at = now() WHERE id = ?", archived);

        assertThat(service(true, 100, 100).sync()).isEqualTo(1);
        assertThat(fake.requests.getFirst()).noneMatch(t -> t.contains("보관 정책"));
    }

    @Test
    void 실행당_상한에서_멈추고_다음_실행에서_나머지를_보낸다() {
        policy("정책 하나", "설명");
        policy("정책 둘", "설명");
        policy("정책 셋", "설명");
        PolicyEmbeddingSyncService sync = service(true, 2, 1);

        assertThat(sync.sync()).isEqualTo(2);
        // 묶음 크기 1이라 두 번 나눠 보낸다
        assertThat(fake.requests).hasSize(2);
        assertThat(sync.sync()).isEqualTo(1);
        assertThat(sync.sync()).isZero();
    }

    @Test
    void 꺼져_있으면_부르지_않는다() {
        policy("정책", "설명");

        assertThat(service(false, 100, 100).sync()).isZero();
        assertThat(fake.requests).isEmpty();
    }

    @Test
    void 인증_과금_같은_오류면_멈추고_앞_묶음은_남는다() {
        policy("정책 하나", "설명");
        policy("정책 둘", "설명");
        policy("정책 셋", "설명");
        fake.failures.put(2, new IllegalStateException("호출 실패"));

        assertThat(service(true, 100, 1).sync()).isEqualTo(1);
        assertThat(fake.requests).hasSize(2);
        assertThat(savedCount()).isEqualTo(1);
    }

    @Test
    void 요청_오류면_그_묶음만_건너뛰고_다음_묶음을_저장한다() {
        policy("정책 하나", "설명");
        policy("정책 둘", "설명");
        policy("정책 셋", "설명");
        fake.failures.put(1, BadRequestException.builder().headers(Headers.builder().build()).build());

        assertThat(service(true, 100, 1).sync()).isEqualTo(2);
        assertThat(fake.requests).hasSize(3);
        assertThat(savedCount()).isEqualTo(2);
        // 건너뛴 정책은 다음 실행에서 다시 보낸다
        assertThat(service(true, 100, 1).sync()).isEqualTo(1);
    }

    private long savedCount() {
        return jdbc.queryForObject("SELECT count(*) FROM policy_embeddings e JOIN policies p ON p.id = e.policy_id "
                + "WHERE p.archived_at IS NULL AND e.model = ?", Long.class, MODEL);
    }

    @Test
    void 벡터_컬럼은_엔티티에_매핑하지_않아도_검증을_통과하고_1536차원으로_저장된다() {
        // 이 테스트가 뜬 것 자체가 ddl-auto=validate 통과다
        assertThat(jdbc.queryForObject("""
                SELECT format_type(a.atttypid, a.atttypmod) FROM pg_attribute a
                WHERE a.attrelid = 'policy_embeddings'::regclass AND a.attname = 'embedding'""", String.class))
                .isEqualTo("vector(1536)");
        long policyId = policy("정책", "설명");
        service(true, 100, 100).sync();
        assertThat(jdbc.queryForObject("SELECT vector_dims(embedding) FROM policy_embeddings WHERE policy_id = ?",
                Integer.class, policyId)).isEqualTo(FakeEmbeddingModel.DIMENSIONS);
    }

    private PolicyEmbeddingSyncService service(boolean enabled, int maxTextsPerRun, int batchSize) {
        AiSearchProperties properties = new AiSearchProperties(enabled, MODEL, maxTextsPerRun, batchSize, 30, 3000,
                Duration.ofSeconds(5), 0.65, 0.75);
        return new PolicyEmbeddingSyncService(fake, policyQueryMapper, policyRepository, properties, transaction);
    }

    private long policy(String title, String description) {
        long policyId = jdbc.queryForObject("INSERT INTO policies DEFAULT VALUES RETURNING id", Long.class);
        long versionId = jdbc.queryForObject("""
                INSERT INTO policy_versions (policy_id, version_no, title, agency_name, description, region_scope_type,
                    application_period_type)
                VALUES (?, 1, ?, '테스트 기관', ?, 'NATIONWIDE', 'ALWAYS_OPEN') RETURNING id""", Long.class,
                policyId, title, description);
        long group = jdbc.queryForObject("""
                INSERT INTO eligibility_rule_groups (policy_version_id, logical_operator, sort_order)
                VALUES (?, 'AND', 0) RETURNING id""", Long.class, versionId);
        jdbc.update("""
                INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
                VALUES (?, 'OTHER', '부모와 따로 사는 청년', true, 0)""", group);
        return policyId;
    }
}
