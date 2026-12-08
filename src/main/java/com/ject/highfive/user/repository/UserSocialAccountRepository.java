package com.ject.highfive.user.repository;

import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.UserSocialAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSocialAccountRepository extends JpaRepository<UserSocialAccount, Long> {

  // 로그인 응답에 회원 정보가 필요하므로 회원도 함께 읽는다
  @EntityGraph(attributePaths = "user")
  Optional<UserSocialAccount> findByProviderAndProviderUserId(
      SocialProvider provider, String providerUserId);

  // 회원 탈퇴 시 애플 refresh token 조회 등 특정 소셜 계정을 찾을 때 쓴다
  Optional<UserSocialAccount> findByUserIdAndProvider(Long userId, SocialProvider provider);

  // 회원 탈퇴: 로그인 수단을 지워 같은 소셜 계정으로 다시 로그인하면 새 회원으로 가입한다
  @Modifying(flushAutomatically = true)
  @Query("delete from UserSocialAccount a where a.user.id = :userId")
  void deleteAllByUserId(@Param("userId") Long userId);
}
