package com.ject.highfive.feed.repository;

import com.ject.highfive.feed.entity.FeedReaction;
import com.ject.highfive.feed.entity.FeedReactionId;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedReactionRepository extends JpaRepository<FeedReaction, FeedReactionId> {

  // save()는 먼저 SELECT하고 없으면 INSERT해서 같은 사용자의 동시 PUT이 PK 위반으로 실패한다.
  // 이미 있으면 아무것도 바꾸지 않아 멱등이다. INSERT IGNORE와 달리 중복 키 외의 오류(글이 지워져 FK 위반 등)는
  // 삼키지 않고 그대로 낸다 (MySQL 전용). 시각은 DB 시간대가 아니라 앱 시계로 받는다
  @Modifying
  @Query(
      value =
          "INSERT INTO feed_reactions (post_id, user_id, created_at)"
              + " VALUES (:postId, :userId, :now)"
              + " ON DUPLICATE KEY UPDATE post_id = post_id",
      nativeQuery = true)
  void insert(
      @Param("postId") Long postId, @Param("userId") Long userId, @Param("now") LocalDateTime now);

  // 파생 delete는 행을 읽은 뒤 지우므로 없을 때도 예외 없이 끝나는 벌크 삭제로 둔다
  @Modifying
  @Query("delete from FeedReaction r where r.id.postId = :postId and r.id.userId = :userId")
  int deleteByPostAndUser(@Param("postId") Long postId, @Param("userId") Long userId);

  long countByIdPostId(Long postId);

  @Query(
      "select r.id.postId as postId, count(r) as count from FeedReaction r"
          + " where r.id.postId in :postIds group by r.id.postId")
  List<PostCount> countByPostIds(@Param("postIds") Collection<Long> postIds);

  // 목록에서 내가 하트를 누른 글
  @Query(
      "select r.id.postId from FeedReaction r"
          + " where r.id.postId in :postIds and r.id.userId = :userId")
  List<Long> findReactedPostIds(
      @Param("postIds") Collection<Long> postIds, @Param("userId") Long userId);

  boolean existsByIdPostIdAndIdUserId(Long postId, Long userId);
}
