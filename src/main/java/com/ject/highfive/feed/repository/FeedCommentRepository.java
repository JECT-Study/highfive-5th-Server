package com.ject.highfive.feed.repository;

import com.ject.highfive.feed.entity.FeedComment;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedCommentRepository extends JpaRepository<FeedComment, Long> {

  Page<FeedComment> findByPostId(Long postId, Pageable pageable);

  // 다른 글의 댓글 id를 주면 없는 것으로 본다
  Optional<FeedComment> findByIdAndPostId(Long id, Long postId);
}
