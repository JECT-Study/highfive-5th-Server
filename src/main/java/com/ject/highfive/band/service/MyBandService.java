package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.MyBandListResponse;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.exception.UserErrorCode;
import com.ject.highfive.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 내 밴드 (#49): 마이페이지·홈의 밴드 카드
@Service
@RequiredArgsConstructor
public class MyBandService {

  private final BandMemberRepository bandMemberRepository;
  private final UserRepository userRepository;

  // 나간 밴드(LEFT)와 삭제된 밴드는 빼고, 합류한 순서로 돌려준다
  @Transactional(readOnly = true)
  public MyBandListResponse getMyBands(Long userId) {
    // 다른 내 정보 API처럼 토큰의 회원이 없으면 빈 목록이 아니라 USER_005로 알린다
    if (!userRepository.existsById(userId)) {
      throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
    }
    return MyBandListResponse.from(
        bandMemberRepository.findAllByUserIdAndStatusAndBandStatusOrderByJoinedAtAscIdAsc(
            userId, BandMemberStatus.ACTIVE, BandStatus.ACTIVE));
  }
}
