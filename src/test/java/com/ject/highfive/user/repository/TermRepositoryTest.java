package com.ject.highfive.user.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.ject.highfive.global.config.ClockConfig;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.Term;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserTermAgreement;
import com.ject.highfive.user.service.CurrentTerms;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

// V2·V22 마이그레이션이 넣은 약관 데이터와 동의 기록 제약을 실제 MySQL에서 확인한다
@MySqlRepositoryTest
class TermRepositoryTest {

  // 서버와 같은 시간대(Asia/Seoul) 기준. IDE에서 단독 실행해도 OS 시간대와 무관하다
  private static final Clock SERVER_CLOCK = Clock.system(ClockConfig.SERVER_ZONE);

  @Autowired TermRepository termRepository;
  @Autowired UserTermAgreementRepository userTermAgreementRepository;
  @Autowired UserRepository userRepository;

  @Test
  @DisplayName("V2·V22로 필수 약관 3개(이용약관·개인정보·만 18세)는 2.0이 현재 버전이고 1.0도 남아 있다")
  void seedsRequiredTerms() {
    List<Term> all =
        termRepository.findAllByEffectiveAtLessThanEqual(LocalDateTime.now(SERVER_CLOCK));

    assertThat(all)
        .extracting(Term::getCode, Term::getVersion, Term::getTitle, Term::isRequired)
        .containsExactlyInAnyOrder(
            tuple("SERVICE", "1.0", "서비스 이용약관", true),
            tuple("PRIVACY", "1.0", "개인정보 수집·이용 동의", true),
            tuple("AGE_OVER_18", "1.0", "만 14세 이상입니다", true),
            tuple("SERVICE", "2.0", "서비스 이용약관", true),
            tuple("PRIVACY", "2.0", "개인정보 수집·이용 동의", true),
            tuple("AGE_OVER_18", "2.0", "만 18세 이상입니다", true));
    // 기존 회원은 2.0에 동의하지 않은 상태라 다시 TERMS로 간다
    assertThat(new CurrentTerms(termRepository, SERVER_CLOCK).find())
        .extracting(Term::getCode, Term::getVersion)
        .containsExactly(
            tuple("SERVICE", "2.0"), tuple("PRIVACY", "2.0"), tuple("AGE_OVER_18", "2.0"));
  }

  @Test
  @DisplayName("같은 회원이 같은 약관 버전에 두 번 기록되지 않는다 (UNIQUE)")
  void agreementIsUniquePerUserAndTerm() {
    User user = userRepository.saveAndFlush(User.signUp());
    Term service =
        termRepository.findAllByEffectiveAtLessThanEqual(LocalDateTime.now(SERVER_CLOCK)).stream()
            .filter(term -> term.getCode().equals("SERVICE"))
            .findFirst()
            .orElseThrow();
    userTermAgreementRepository.saveAndFlush(
        new UserTermAgreement(user, service, true, LocalDateTime.now(SERVER_CLOCK)));

    assertThatThrownBy(
            () ->
                userTermAgreementRepository.saveAndFlush(
                    new UserTermAgreement(user, service, false, LocalDateTime.now(SERVER_CLOCK))))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
