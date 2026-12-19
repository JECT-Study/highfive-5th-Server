package com.ject.highfive.user.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 로그인 수단. 탈퇴하면 이 행을 지워 같은 소셜 계정으로 다시 로그인하면 새 계정이 된다 (11/13 회의 B6)
@Getter
@Entity
@Table(
    name = "user_social_accounts",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_user_social_accounts_provider_user",
            columnNames = {"provider", "provider_user_id"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserSocialAccount extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private SocialProvider provider;

  // 소셜 ID 토큰의 sub. OIDC 명세상 대소문자를 구분하는 값이라, DB 기본 정렬 규칙(utf8mb4_unicode_ci)
  // 대신 utf8mb4_bin으로 저장·비교한다 (AbC와 abc가 같은 계정으로 묶이지 않도록, UNIQUE도 같은 기준)
  @Column(
      name = "provider_user_id",
      nullable = false,
      columnDefinition = "varchar(255) collate utf8mb4_bin")
  private String providerUserId;

  // 애플 로그인 시 인가 코드 교환으로 받은 refresh token(AES-256-GCM 암호문). 탈퇴 시 애플 토큰 폐기에 쓴다
  @Column(name = "apple_refresh_token", length = 1000)
  private String appleRefreshToken;

  // 위 토큰을 발급받은 번들 ID. 폐기할 때 같은 값이 필요하다. JECT-336 이전에 저장한 토큰은 null
  @Column(name = "apple_client_id")
  private String appleClientId;

  @Builder
  private UserSocialAccount(
      User user,
      SocialProvider provider,
      String providerUserId,
      String appleRefreshToken,
      String appleClientId) {
    this.user = user;
    this.provider = provider;
    this.providerUserId = providerUserId;
    this.appleRefreshToken = appleRefreshToken;
    this.appleClientId = appleClientId;
  }

  public void updateAppleToken(String encryptedRefreshToken, String clientId) {
    this.appleRefreshToken = encryptedRefreshToken;
    this.appleClientId = clientId;
  }
}
