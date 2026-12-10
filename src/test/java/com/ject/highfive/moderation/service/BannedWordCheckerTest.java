package com.ject.highfive.moderation.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.moderation.exception.ModerationErrorCode;
import com.ject.highfive.moderation.repository.BannedWordRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BannedWordCheckerTest {

  private final BannedWordRepository repository = mock(BannedWordRepository.class);
  private final BannedWordChecker checker = new BannedWordChecker(repository);

  @BeforeEach
  void setUp() {
    when(repository.findAllWords()).thenReturn(List.of("나쁜말", "BadWord"));
  }

  private void assertBanned(String... texts) {
    assertThatThrownBy(() -> checker.check(texts))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ModerationErrorCode.BANNED_WORD);
  }

  @Test
  @DisplayName("금지어가 들어 있으면 막는다")
  void containsBannedWord() {
    assertBanned("이건 나쁜말이에요");
  }

  @Test
  @DisplayName("띄어 쓰거나 대소문자를 바꿔도 막는다")
  void ignoresSpacesAndCase() {
    assertBanned("나 쁜 말");
    assertBanned("this is BADWORD");
  }

  @Test
  @DisplayName("여러 칸 중 하나라도 걸리면 막고, null 칸은 건너뛴다")
  void checksEveryText() {
    assertBanned(null, "정상 이름", "소개에 나쁜말");
  }

  @Test
  @DisplayName("금지어가 없으면 통과한다")
  void clean() {
    assertThatCode(() -> checker.check("안녕하세요 공연 문의드려요")).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("금지어 테이블이 비어 있으면 통과한다")
  void noWords() {
    when(repository.findAllWords()).thenReturn(List.of());

    assertThatCode(() -> checker.check("나쁜말")).doesNotThrowAnyException();
  }
}
