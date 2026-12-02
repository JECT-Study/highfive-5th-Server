package com.ject.highfive.feed.repository;

import com.ject.highfive.feed.entity.FeedReaction;
import com.ject.highfive.feed.entity.FeedReactionId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedReactionRepository extends JpaRepository<FeedReaction, FeedReactionId> {

  // save()는 먼저 SELECT하고 없으면 INSERT해서 같은 사용자의 동시 PUT이 PK 위반으로 실패한다.
  // INSERT IGNORE는 이미 있으면 0행으로 끝나 멱등이다 (MySQL 전용)
  @Modifying
  @Query(
      value =
          "INSERT IGNORE INTO feed_reactions (post_id, user_id, created_at)"
              + " VALUES (:postId, :userId, NOW(6))",
      nativeQuery = true)
  int insertIgnore(@Param("postId") Long postId, @Param("userId") Long userId);

  // 파생 delete는 행을 읽은 뒤 지우므로 없을 때도 예외 없이 끝나는 벌크 삭제로 둔다
  @Modifying
  @Query("delete from FeedReaction r where r.id.postId = :postId and r.id.userId = :userId")
  int deleteByPostAndUser(@Param("postId") Long postId, @Param("userId") Long userId);

  long countByIdPostId(Long postId);
}
