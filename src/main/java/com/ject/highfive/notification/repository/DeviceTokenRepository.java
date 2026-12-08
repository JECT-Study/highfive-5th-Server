package com.ject.highfive.notification.repository;

import com.ject.highfive.notification.entity.DeviceToken;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// 삭제는 모두 벌크 DELETE다. 파생 삭제(deleteBy...)는 행을 읽어 하나씩 지우고, 같은 트랜잭션의
// INSERT·UPDATE보다 늦게 실행돼 UNIQUE(token)에 걸릴 수 있다
public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

  Optional<DeviceToken> findByUserId(Long userId);

  List<DeviceToken> findAllByUserIdIn(Collection<Long> userIds);

  // 같은 기기를 쓰던 다른 회원의 행. 같은 기기에서 계정을 바꿔 로그인한 경우다
  @Modifying(flushAutomatically = true)
  @Query("delete from DeviceToken d where d.token = :token and d.userId <> :userId")
  int deleteOthersHavingToken(@Param("token") String token, @Param("userId") Long userId);

  @Modifying(flushAutomatically = true)
  @Query("delete from DeviceToken d where d.userId = :userId")
  int deleteAllByUserId(@Param("userId") Long userId);

  // FCM이 더 이상 없는 토큰이라고 답한 경우. 그사이 새 토큰으로 바뀌었으면 지우지 않는다
  @Modifying(flushAutomatically = true)
  @Query("delete from DeviceToken d where d.userId = :userId and d.token = :token")
  int deleteByUserIdAndToken(@Param("userId") Long userId, @Param("token") String token);
}
