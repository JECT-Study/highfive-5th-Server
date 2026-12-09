package com.ject.highfive.auth.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 스토어 심사 테스터용 로그인 계정. 관리자 화면 없이 운영자가 DB SQL로 직접 만든다.
// 비밀번호는 BCrypt 해시만 저장하고, 로그인하면 연결된 회원(userId)으로 서비스 토큰을 발급한다
@Getter
@Entity
@Table(name = "review_accounts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewAccount extends BaseTimeEntity {

  public static final int LOGIN_ID_MAX_LENGTH = 50;
  public static final int PASSWORD_MAX_LENGTH = 100;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "login_id", nullable = false, unique = true, length = LOGIN_ID_MAX_LENGTH)
  private String loginId;

  @Column(name = "password_hash", nullable = false, length = 100)
  private String passwordHash;

  @Column(name = "user_id", nullable = false, unique = true)
  private Long userId;

  @Builder
  private ReviewAccount(String loginId, String passwordHash, Long userId) {
    this.loginId = loginId;
    this.passwordHash = passwordHash;
    this.userId = userId;
  }
}
