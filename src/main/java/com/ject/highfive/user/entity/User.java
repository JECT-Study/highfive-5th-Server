package com.ject.highfive.user.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 서비스 안의 사람 1명 + 개인 프로필. 로그인 수단은 UserSocialAccount로 분리한다
@Getter
@Entity
@Table(
    name = "users",
    uniqueConstraints =
        @UniqueConstraint(name = User.NICKNAME_UNIQUE_CONSTRAINT, columnNames = "nickname"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

  // 닉네임 규칙: 2~10자, 한글(완성형)·영문·숫자만. 요청 검증과 닉네임 확인 API가 함께 쓴다
  public static final int NICKNAME_MIN_LENGTH = 2;
  public static final int NICKNAME_MAX_LENGTH = 10;
  public static final String NICKNAME_REGEX = "^[가-힣a-zA-Z0-9]+$";
  public static final String NICKNAME_UNIQUE_CONSTRAINT = "uk_users_nickname";
  public static final int PROFILE_IMAGE_URL_MAX_LENGTH = 500;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // 프로필을 만들기 전과 탈퇴 후에는 null. 영문 대소문자를 구분하므로(Rock ≠ rock)
  // DB 기본 정렬 규칙(utf8mb4_unicode_ci) 대신 utf8mb4_bin으로 저장·비교한다 (UNIQUE도 같은 기준)
  @Column(columnDefinition = "varchar(10) collate utf8mb4_bin")
  private String nickname;

  @Column(name = "profile_image_url", length = PROFILE_IMAGE_URL_MAX_LENGTH)
  private String profileImageUrl;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private UserStatus status;

  @Column(name = "push_chat_enabled", nullable = false)
  private boolean pushChatEnabled;

  @Column(name = "push_invite_enabled", nullable = false)
  private boolean pushInviteEnabled;

  @Column(name = "push_concert_enabled", nullable = false)
  private boolean pushConcertEnabled;

  @Column(name = "push_ticket_enabled", nullable = false)
  private boolean pushTicketEnabled;

  @Column(name = "withdrawn_at")
  private LocalDateTime withdrawnAt;

  private User(UserStatus status) {
    this.status = status;
    this.pushChatEnabled = true;
    this.pushInviteEnabled = true;
    this.pushConcertEnabled = true;
    this.pushTicketEnabled = true;
  }

  // 소셜 로그인으로 처음 가입한 회원. 약관·프로필을 끝내면 ACTIVE가 된다
  public static User signUp() {
    return new User(UserStatus.PENDING);
  }

  // 개인 프로필 저장. 온보딩 중(PENDING)이면 이때 ACTIVE가 된다 (마이페이지 수정에도 쓴다)
  public void updateProfile(String nickname, String profileImageUrl) {
    this.nickname = nickname;
    this.profileImageUrl = profileImageUrl;
    if (status == UserStatus.PENDING) {
      status = UserStatus.ACTIVE;
    }
  }

  // 계정 설정의 푸시 알림 토글 4개를 한 번에 저장한다. 앱의 "푸시 알림 받기"는 4개를 모두 끄고 켜는 것이다.
  // 토글은 푸시 발송만 막고 알림 페이지에는 그대로 쌓인다
  public void updateNotificationSettings(
      boolean chatEnabled, boolean inviteEnabled, boolean concertEnabled, boolean ticketEnabled) {
    this.pushChatEnabled = chatEnabled;
    this.pushInviteEnabled = inviteEnabled;
    this.pushConcertEnabled = concertEnabled;
    this.pushTicketEnabled = ticketEnabled;
  }

  // 회원 탈퇴. 닉네임·사진을 지워 닉네임을 다른 회원이 다시 쓸 수 있게 한다.
  // 피드·댓글·채팅에 남은 기록은 회원 행을 그대로 참조하고 "탈퇴한 사용자"로 보여 준다
  public void withdraw(LocalDateTime now) {
    if (status == UserStatus.WITHDRAWN) {
      throw new IllegalStateException("이미 탈퇴한 회원입니다.");
    }
    this.status = UserStatus.WITHDRAWN;
    this.nickname = null;
    this.profileImageUrl = null;
    this.withdrawnAt = now;
  }
}
