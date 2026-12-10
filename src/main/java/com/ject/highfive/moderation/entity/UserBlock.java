package com.ject.highfive.moderation.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 사람이 사람을 차단한 기록 (#60). 계정 단위라 밴드 대표자가 바뀌어도 넘어가지 않는다
@Getter
@Entity
@Table(name = "user_blocks")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserBlock {

  public static final String BLOCKER_BLOCKED_UNIQUE_CONSTRAINT = "uk_user_blocks_blocker_blocked";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "blocker_user_id", nullable = false)
  private Long blockerUserId;

  @Column(name = "blocked_user_id", nullable = false)
  private Long blockedUserId;

  @CreatedDate
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  private UserBlock(Long blockerUserId, Long blockedUserId) {
    this.blockerUserId = blockerUserId;
    this.blockedUserId = blockedUserId;
  }

  public static UserBlock of(Long blockerUserId, Long blockedUserId) {
    Objects.requireNonNull(blockerUserId, "blockerUserId");
    Objects.requireNonNull(blockedUserId, "blockedUserId");
    if (blockerUserId.equals(blockedUserId)) {
      throw new IllegalArgumentException("자기 자신은 차단할 수 없습니다.");
    }
    return new UserBlock(blockerUserId, blockedUserId);
  }
}
