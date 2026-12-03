package com.ject.highfive.feed.repository;

import com.ject.highfive.feed.entity.FeedPost;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FeedPostRepository extends JpaRepository<FeedPost, Long> {

  interface PostBand {

    Long getPostId();

    Long getBandId();
  }

  interface PostImage {

    Long getPostId();

    String getFileKey();
  }

  // 보이는 글 = 전체 공개 글 + 내 밴드가 공개 대상인 글. teamOnly면 전체 공개 조건을 빼 "내 밴드가 쓴 글"만 남긴다.
  // 교집합은 exists로 봐서 글이 여러 밴드를 가져도 행이 중복되지 않는다
  @Query(
      """
      select p from FeedPost p
      where p.concertId = :concertId
        and p.notice = :notice
        and (
          (:teamOnly = false
            and p.visibility = com.ject.highfive.feed.entity.FeedVisibility.ALL)
          or exists (
            select 1 from FeedPost q join q.bandIds b
            where q.id = p.id and b in :myBandIds)
        )
      """)
  Page<FeedPost> findVisible(
      @Param("concertId") Long concertId,
      @Param("notice") boolean notice,
      @Param("myBandIds") Set<Long> myBandIds,
      @Param("teamOnly") boolean teamOnly,
      Pageable pageable);

  @Query(
      "select p.id as postId, b as bandId from FeedPost p join p.bandIds b where p.id in :postIds")
  List<PostBand> findBandRows(@Param("postIds") Collection<Long> postIds);

  // 사진만, sortOrder 오름차순. 글마다 첫 행이 썸네일이다
  @Query(
      """
      select p.id as postId, a.fileKey as fileKey
      from FeedPost p join p.attachments a
      where p.id in :postIds
        and a.kind = com.ject.highfive.feed.entity.FeedAttachmentKind.IMAGE
      order by a.sortOrder
      """)
  List<PostImage> findImageRows(@Param("postIds") Collection<Long> postIds);
}
