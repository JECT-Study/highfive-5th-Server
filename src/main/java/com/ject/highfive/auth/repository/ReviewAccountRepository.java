package com.ject.highfive.auth.repository;

import com.ject.highfive.auth.entity.ReviewAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewAccountRepository extends JpaRepository<ReviewAccount, Long> {

  Optional<ReviewAccount> findByLoginId(String loginId);
}
