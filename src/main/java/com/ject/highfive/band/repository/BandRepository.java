package com.ject.highfive.band.repository;

import com.ject.highfive.band.entity.Band;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BandRepository extends JpaRepository<Band, Long> {

  // 살아 있는 밴드 중 같은 이름이 있는지. 대소문자는 컬럼 정렬 규칙(utf8mb4_bin)대로 구분한다
  boolean existsByActiveName(String activeName);

  boolean existsByInviteCode(String inviteCode);
}
