package com.ject.highfive.notification.repository;

import com.ject.highfive.notification.entity.Notification;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

  // 내 알림 최신순. 같은 시각이면 나중에 저장한 것이 먼저 (인덱스 receiver_user_id, created_at, id)
  Page<Notification> findByReceiverUserIdOrderByCreatedAtDescIdDesc(
      Long receiverUserId, Pageable pageable);

  long countByReceiverUserIdAndReadAtIsNull(Long receiverUserId);

  // 다른 회원의 알림도 없는 알림과 똑같이 보이도록 받는 사람까지 함께 찾는다
  Optional<Notification> findByIdAndReceiverUserId(Long id, Long receiverUserId);

  // 안 읽은 내 알림을 한 번에 읽음 처리한다. 벌크 UPDATE는 Auditing을 거치지 않아 updated_at도 직접 쓴다
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update Notification n set n.readAt = :now, n.updatedAt = :now"
          + " where n.receiverUserId = :receiverUserId and n.readAt is null")
  int readAll(@Param("receiverUserId") Long receiverUserId, @Param("now") LocalDateTime now);

  // 탈퇴한 회원이 받은 알림을 지운다 (개인정보 즉시 파기)
  @Modifying(flushAutomatically = true)
  @Query("delete from Notification n where n.receiverUserId = :receiverUserId")
  int deleteAllByReceiverUserId(@Param("receiverUserId") Long receiverUserId);
}
