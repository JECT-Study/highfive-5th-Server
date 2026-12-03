package com.ject.highfive.feed.service;

import com.ject.highfive.feed.dto.FeedReactionResponse;
import com.ject.highfive.feed.repository.FeedReactionRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 누르기·취소 모두 멱등이다 (API 명세 4.10). 같은 사용자의 PUT·DELETE가 거의 동시에 오면 서버가 받은 순서대로
// 처리되므로 앱이 버튼 요청을 하나씩 보내야 한다 (스펙 3.6)
@Service
@Transactional
@RequiredArgsConstructor
public class FeedReactionService {

  private final FeedAccessChecker accessChecker;
  private final FeedReactionRepository reactionRepository;
  private final Clock clock;

  public FeedReactionResponse react(Long feedId, Long userId) {
    accessChecker.loadReadable(feedId, userId);
    reactionRepository.insert(feedId, userId, LocalDateTime.now(clock));
    return new FeedReactionResponse(reactionRepository.countByIdPostId(feedId));
  }

  public FeedReactionResponse cancel(Long feedId, Long userId) {
    accessChecker.loadReadable(feedId, userId);
    reactionRepository.deleteByPostAndUser(feedId, userId);
    return new FeedReactionResponse(reactionRepository.countByIdPostId(feedId));
  }
}
