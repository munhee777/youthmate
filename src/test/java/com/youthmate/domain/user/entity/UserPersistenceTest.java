package com.youthmate.domain.user.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.youthmate.domain.region.entity.Region;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.enums.ConsentType;
import com.youthmate.domain.user.enums.EmailTokenPurpose;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class UserPersistenceTest {

    @Autowired
    EntityManager em;

    @Test
    void 회원가입에_필요한_엔티티를_저장하고_다시_읽는다() {
        User user = User.create();
        em.persist(user);

        UserAuthIdentity identity = UserAuthIdentity.local(user, "  Test@Example.COM ", "hashed-password");
        em.persist(identity);
        em.persist(AuthEmailToken.issue(identity, EmailTokenPurpose.EMAIL_VERIFICATION,
                "a".repeat(64), Instant.now().plus(24, ChronoUnit.HOURS)));
        em.persist(UserConsent.agree(user, ConsentType.PRIVACY_COLLECTION, "2026-11-16"));

        Region gwangjin = em.createQuery("select r from Region r where r.code = :code", Region.class)
                .setParameter("code", "1121500000")
                .getSingleResult();
        em.persist(UserProfile.create(user, new ProfileData(LocalDate.of(2000, 1, 1), gwangjin.getId(),
                EmploymentStatus.STUDENT, IncomeAnswer.NOT_ANSWERED, IncomeAnswer.NOT_ANSWERED, SizeAnswer.NOT_ANSWERED,
                ChoiceAnswer.notAnswered(), ChoiceAnswer.notAnswered(), ChoiceAnswer.notAnswered(),
                ExtrasAnswer.notAnswered(), new ExtrasAnswer<>(ProfileInputStatus.PROVIDED, Set.of(SpecialTarget.SOLDIER)))));

        em.flush();
        em.clear();

        User foundUser = em.find(User.class, user.getId());
        assertThat(foundUser.getCreatedAt()).isNotNull();
        assertThat(foundUser.getUpdatedAt()).isNotNull();

        UserAuthIdentity foundIdentity = em.find(UserAuthIdentity.class, identity.getId());
        assertThat(foundIdentity.getProvider()).isEqualTo(AuthProvider.LOCAL);
        assertThat(foundIdentity.getProviderSubject()).isEqualTo(String.valueOf(user.getId()));
        assertThat(foundIdentity.getLoginEmailNormalized()).isEqualTo("test@example.com");
        assertThat(foundIdentity.getEmailVerifiedAt()).isNull();

        UserProfile foundProfile = em.find(UserProfile.class, user.getId());
        assertThat(foundProfile.getUserId()).isEqualTo(user.getId());
        assertThat(foundProfile.getResidenceRegionId()).isEqualTo(gwangjin.getId());
        assertThat(foundProfile.getPersonalIncomeStatus()).isEqualTo(ProfileInputStatus.NOT_ANSWERED);
        assertThat(foundProfile.getHouseholdIncomeStatus()).isEqualTo(ProfileInputStatus.NOT_ANSWERED);
        assertThat(foundProfile.getHouseholdSizeStatus()).isEqualTo(ProfileInputStatus.NOT_ANSWERED);
        assertThat(foundProfile.getSpecialTargetsStatus()).isEqualTo(ProfileInputStatus.PROVIDED);
        assertThat(foundProfile.getSpecialTargets()).containsExactly(SpecialTarget.SOLDIER);
        assertThat(foundProfile.getProfileRevision()).isEqualTo(1);
        assertThat(foundProfile.getUpdatedAt()).isNotNull();

        Region foundRegion = em.find(Region.class, gwangjin.getId());
        assertThat(foundRegion.getName()).isEqualTo("광진구");
        assertThat(foundRegion.getParent().getName()).isEqualTo("서울특별시");
    }

    @Test
    void 소셜_수단은_이메일과_비밀번호_없이_저장된다() {
        User user = User.create();
        em.persist(user);
        UserAuthIdentity kakao = UserAuthIdentity.social(user, AuthProvider.KAKAO, "kakao-12345");
        em.persist(kakao);
        em.flush();

        assertThat(kakao.getLoginEmailNormalized()).isNull();
        assertThat(kakao.getPasswordHash()).isNull();
    }

    @Test
    void 저장되지_않은_사용자로는_LOCAL_수단을_만들_수_없다() {
        assertThatThrownBy(() -> UserAuthIdentity.local(User.create(), "a@test.com", "hash"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 소셜_수단에_LOCAL을_넘기면_거부한다() {
        User user = User.create();
        em.persist(user);
        assertThatThrownBy(() -> UserAuthIdentity.social(user, AuthProvider.LOCAL, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
