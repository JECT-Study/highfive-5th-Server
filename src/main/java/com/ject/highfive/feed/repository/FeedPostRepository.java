package com.ject.highfive.feed.repository;

import com.ject.highfive.feed.entity.FeedPost;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedPostRepository extends JpaRepository<FeedPost, Long> {}
