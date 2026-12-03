package com.ject.highfive.feed.repository;

// 글 id별 개수 (댓글 수, 반응 수)
public interface PostCount {

  Long getPostId();

  Long getCount();
}
