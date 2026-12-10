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

// 금지어 하나 (#60). 운영자가 DB에 직접 넣고 지운다. 서버는 읽기만 하고, of는 테스트에서 쓴다
@Getter
@Entity
@Table(name = "banned_words")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BannedWord {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "word", nullable = false, length = 50)
  private String word;

  @CreatedDate
  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  private BannedWord(String word) {
    this.word = word;
  }

  public static BannedWord of(String word) {
    Objects.requireNonNull(word, "word");
    return new BannedWord(word);
  }
}
