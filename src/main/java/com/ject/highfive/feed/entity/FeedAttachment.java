package com.ject.highfive.feed.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 사진(IMAGE)과 첨부 파일(FILE). 크기(size_bytes)는 업로드 연동 때 채우므로 아직 엔티티에 없다
@Getter
@Entity
@Table(name = "feed_attachments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedAttachment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false)
  private FeedAttachmentKind kind;

  @Column(name = "file_key", nullable = false, length = 500)
  private String fileKey;

  @Column(name = "file_name", length = 255)
  private String fileName;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  private FeedAttachment(FeedAttachmentKind kind, String fileKey, String fileName, int sortOrder) {
    this.kind = kind;
    this.fileKey = fileKey;
    this.fileName = fileName;
    this.sortOrder = sortOrder;
  }

  public static FeedAttachment image(String fileKey, int sortOrder) {
    return new FeedAttachment(FeedAttachmentKind.IMAGE, fileKey, null, sortOrder);
  }

  public static FeedAttachment file(String fileKey, String fileName, int sortOrder) {
    return new FeedAttachment(FeedAttachmentKind.FILE, fileKey, fileName, sortOrder);
  }
}
