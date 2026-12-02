package com.ject.highfive.feed.entity;

import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 피드 글. 글이 보이는 밴드(bandIds)·링크·첨부를 함께 들고 있고, 글을 지우면 모두 함께 지워진다 (D15)
@Getter
@Entity
@Table(name = "feed_posts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedPost extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "concert_id", nullable = false)
  private Long concertId;

  @Column(name = "author_user_id", nullable = false)
  private Long authorUserId;

  @Column(name = "is_notice", nullable = false)
  private boolean notice;

  @Enumerated(EnumType.STRING)
  @Column(name = "visibility", nullable = false)
  private FeedVisibility visibility;

  @Column(name = "title", nullable = false, length = 100)
  private String title;

  @Column(name = "body", nullable = false, length = 2000)
  private String body;

  // 사진·첨부·링크·밴드만 바뀌어도 feed_posts에 UPDATE가 나가게 해 updated_at이 갱신되도록 둔다.
  // API로는 노출하지 않는다(클라이언트가 version을 주고받지 않음)
  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  @ElementCollection
  @CollectionTable(name = "feed_post_bands", joinColumns = @JoinColumn(name = "post_id"))
  @Column(name = "band_id", nullable = false)
  private Set<Long> bandIds = new HashSet<>();

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
  @JoinColumn(name = "post_id", nullable = false)
  @OrderBy("sortOrder ASC")
  private List<FeedAttachment> attachments = new ArrayList<>();

  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
  @JoinColumn(name = "post_id", nullable = false)
  @OrderBy("sortOrder ASC")
  private List<FeedLink> links = new ArrayList<>();

  @Builder
  private FeedPost(
      Long concertId,
      Long authorUserId,
      boolean notice,
      FeedVisibility visibility,
      String title,
      String body,
      Set<Long> bandIds,
      List<FeedAttachment> attachments,
      List<FeedLink> links) {
    this.concertId = concertId;
    this.authorUserId = authorUserId;
    this.notice = notice;
    this.visibility = visibility;
    this.title = title;
    this.body = body;
    this.bandIds.addAll(bandIds);
    this.attachments.addAll(attachments);
    this.links.addAll(links);
  }

  // 수정은 전체 교체다. 컬렉션은 새로 대입하지 않고 비운 뒤 채워야 orphanRemoval이 빠진 행을 지운다
  public void update(
      boolean notice,
      FeedVisibility visibility,
      String title,
      String body,
      Set<Long> bandIds,
      List<FeedAttachment> attachments,
      List<FeedLink> links) {
    this.notice = notice;
    this.visibility = visibility;
    this.title = title;
    this.body = body;
    this.bandIds.clear();
    this.bandIds.addAll(bandIds);
    this.attachments.clear();
    this.attachments.addAll(attachments);
    this.links.clear();
    this.links.addAll(links);
  }
}
