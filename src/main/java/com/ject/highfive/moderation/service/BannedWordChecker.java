package com.ject.highfive.moderation.service;

import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.exception.ModerationErrorCode;
import com.ject.highfive.moderation.repository.BannedWordRepository;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 금지어 검사 (#60). 채팅, 모집 공고, 공연 제목, 피드 게시글·댓글, 밴드 이름·소개를 저장하기 전에 부른다.
// 대소문자와 공백을 무시하고 포함 여부를 본다 ("나 쁜 말"도 막는다).
// 운영자가 DB를 직접 고치므로 캐시하지 않고 매번 읽는다 (금지어가 많아지면 캐시를 검토)
@Component
@RequiredArgsConstructor
public class BannedWordChecker {

  private static final Pattern WHITESPACE = Pattern.compile("\\s+");

  private final BannedWordRepository bannedWordRepository;

  // 여러 칸(예: 밴드 이름과 소개)을 한 번에 검사할 수 있다. null인 칸은 건너뛴다
  @Transactional(readOnly = true)
  public void check(String... texts) {
    List<String> words =
        bannedWordRepository.findAllWords().stream()
            .map(BannedWordChecker::normalize)
            .filter(word -> !word.isEmpty())
            .toList();
    if (words.isEmpty()) {
      return;
    }
    for (String text : texts) {
      if (text == null) {
        continue;
      }
      String normalized = normalize(text);
      if (words.stream().anyMatch(normalized::contains)) {
        throw new BusinessException(ModerationErrorCode.BANNED_WORD);
      }
    }
  }

  private static String normalize(String text) {
    return WHITESPACE.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
  }
}
