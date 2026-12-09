package com.ject.highfive.auth.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.auth.entity.ReviewAccount;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlRepositoryTest
class ReviewAccountRepositoryTest {

  @Autowired UserRepository userRepository;
  @Autowired ReviewAccountRepository reviewAccountRepository;
  @Autowired EntityManager entityManager;

  @Test
  @DisplayName("운영자 수동 SQL INSERT로 만든 심사 계정을 아이디로 찾고, 아이디는 대소문자를 구분한다")
  void manualSqlInsertIsFoundByCaseSensitiveLoginId() {
    User user = userRepository.saveAndFlush(User.signUp());
    entityManager
        .createNativeQuery(
            "insert into review_accounts (login_id, password_hash, user_id)"
                + " values (:loginId, :hash, :userId)")
        .setParameter("loginId", "review-ios")
        .setParameter("hash", "$2a$10$abcdefghijklmnopqrstuuJ2s6m8k7cX9a5qvYb1z3eQ0wHnLr0iK")
        .setParameter("userId", user.getId())
        .executeUpdate();
    entityManager.clear();

    ReviewAccount account = reviewAccountRepository.findByLoginId("review-ios").orElseThrow();

    assertThat(account.getUserId()).isEqualTo(user.getId());
    assertThat(account.getCreatedAt()).isNotNull();
    assertThat(reviewAccountRepository.findByLoginId("REVIEW-IOS")).isEmpty();
  }
}
