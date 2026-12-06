package com.ject.highfive.concert.repository;

import com.ject.highfive.concert.entity.Concert;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface ConcertRepository extends JpaRepository<Concert, Long> {

  // 수정·공고 작성이 같은 공연을 동시에 다루면 차례로 처리한다 (의사결정 D12).
  // 같은 version으로 거의 동시에 온 두 수정 중 뒤 요청은 앞 요청이 커밋한 뒤 버전 비교에서 409가 된다
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Concert> findByIdAndDeletedAtIsNull(Long id);

  // 합동공연 페이지 조회(JECT-227)용. 위 메서드의 락은 수정끼리 차례로 처리하려는 것이라 읽기는 줄을 세우지 않는다.
  // findWithoutLock…의 WithoutLock은 Spring Data가 무시하는 부분으로, 락 걸린 메서드와 이름으로 구분한다
  Optional<Concert> findWithoutLockByIdAndDeletedAtIsNull(Long id);

  // 회원 탈퇴: 삭제될 밴드가 주최한 공연 (환불 대기 확인용)
  List<Concert> findAllByHostBandIdInAndDeletedAtIsNullOrderByIdAsc(Collection<Long> hostBandIds);
}
