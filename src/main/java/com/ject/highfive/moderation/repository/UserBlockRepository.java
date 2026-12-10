package com.ject.highfive.moderation.repository;

import com.ject.highfive.moderation.entity.UserBlock;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserBlockRepository extends JpaRepository<UserBlock, Long> {

  boolean existsByBlockerUserIdAndBlockedUserId(Long blockerUserId, Long blockedUserId);
}
