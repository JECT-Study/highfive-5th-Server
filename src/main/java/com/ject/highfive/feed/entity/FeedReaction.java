package com.ject.highfive.feed.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 피드 하트. 같은 사용자의 동시 PUT이 PK 위반 없이 멱등이도록 행은 JPA save가 아니라
// FeedReactionRepository.insertIgnore로만 넣는다. 그래서 만드는 생성자와 쓰기 컬럼이 없다
@Getter
@Entity
@Table(name = "feed_reactions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedReaction {

  @EmbeddedId private FeedReactionId id;

  @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
  private LocalDateTime createdAt;
}
