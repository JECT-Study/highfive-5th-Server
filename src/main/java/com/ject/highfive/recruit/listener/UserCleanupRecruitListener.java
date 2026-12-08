package com.ject.highfive.recruit.listener;

import com.ject.highfive.recruit.repository.RecruitPostFavoriteRepository;
import com.ject.highfive.user.service.UserWithdrawnEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// 회원 탈퇴 시 모집 공고 찜을 탈퇴 트랜잭션 안에서(커밋 전) 함께 삭제한다
@Component
@RequiredArgsConstructor
public class UserCleanupRecruitListener {

  private final RecruitPostFavoriteRepository recruitPostFavoriteRepository;

  @EventListener
  public void onWithdrawn(UserWithdrawnEvent event) {
    recruitPostFavoriteRepository.deleteAllByUserId(event.userId());
  }
}
