package com.ject.highfive.feed.repository;

import com.ject.highfive.feed.entity.FeedComment;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedCommentRepository extends JpaRepository<FeedComment, Long> {

  Page<FeedComment> findByPostId(Long postId, Pageable pageable);

  // 목록 카드의 댓글 수. 댓글이 없는 글은 행이 없다
  @Query(
      "select c.postId as postId, count(c) as count from FeedComment c"
          + " where c.postId in :postIds group by c.postId")
  List<PostCount> countByPostIds(@Param("postIds") Collection<Long> postIds);

  // 다른 글의 댓글 id를 주면 없는 것으로 본다
  Optional<FeedComment> findByIdAndPostId(Long id, Long postId);
}
