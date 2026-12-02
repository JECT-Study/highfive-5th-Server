package com.ject.highfive.feed.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "feed_post_links")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FeedLink {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "url", nullable = false, length = 500)
  private String url;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  private FeedLink(String url, int sortOrder) {
    this.url = url;
    this.sortOrder = sortOrder;
  }

  public static FeedLink of(String url, int sortOrder) {
    return new FeedLink(url, sortOrder);
  }
}
