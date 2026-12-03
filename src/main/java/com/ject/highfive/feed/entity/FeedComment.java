package com.ject.highfive.feed.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

// 피드 댓글. 수정이 없어 updated_at이 없으므로 BaseTimeEntity 대신 created_at만 직접 채운다
@Getter
@Entity
@Table(name = "feed_comments")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedComment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "post_id", nullable = false)
  private Long postId;

  @Column(name = "author_user_id", nullable = false)
  private Long authorUserId;

  @Column(name = "body", nullable = false, length = 1000)
  private String body;

  @CreatedDate
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Builder
  private FeedComment(Long postId, Long authorUserId, String body) {
    this.postId = postId;
    this.authorUserId = authorUserId;
    this.body = body;
  }
}
