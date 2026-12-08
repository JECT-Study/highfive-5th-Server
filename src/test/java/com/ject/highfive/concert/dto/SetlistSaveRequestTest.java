package com.ject.highfive.concert.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.ject.highfive.concert.entity.SetlistSongType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SetlistSaveRequestTest {

  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();

  private static SetlistSongRequest searched() {
    return new SetlistSongRequest(
        SetlistSongType.SEARCHED, "Wonderwall", "abc123", "Oasis", 258, "https://img/1");
  }

  private static SetlistSongRequest original(String title, String artist) {
    return new SetlistSongRequest(SetlistSongType.ORIGINAL, title, null, artist, null, null);
  }

  private static SetlistSaveRequest request(SetlistSongRequest... songs) {
    return new SetlistSaveRequest(Arrays.asList(songs));
  }

  private static boolean valid(SetlistSaveRequest request) {
    return VALIDATOR.validate(request).isEmpty();
  }

  @Test
  @DisplayName("정상 요청과 빈 배열은 통과한다")
  void validAndEmpty() {
    assertThat(valid(request(searched(), original("새벽의 노래", null)))).isTrue();
    assertThat(valid(request())).isTrue();
  }

  @Test
  @DisplayName("songs가 null이거나 원소가 null이면 거절한다")
  void songsNullAndNullElement() {
    assertThat(valid(new SetlistSaveRequest(null))).isFalse();
    assertThat(valid(new SetlistSaveRequest(Arrays.asList(searched(), null)))).isFalse();
  }

  @Test
  @DisplayName("곡 수는 50곡까지, 51곡은 거절한다")
  void maxSongs() {
    List<SetlistSongRequest> fifty =
        Stream.generate(SetlistSaveRequestTest::searched).limit(50).toList();
    List<SetlistSongRequest> fiftyOne =
        Stream.generate(SetlistSaveRequestTest::searched).limit(51).toList();

    assertThat(valid(new SetlistSaveRequest(fifty))).isTrue();
    assertThat(valid(new SetlistSaveRequest(fiftyOne))).isFalse();
  }

  @Test
  @DisplayName("type과 제목은 필수다")
  void requiredFields() {
    assertThat(valid(request(new SetlistSongRequest(null, "곡", null, null, null, null)))).isFalse();
    assertThat(valid(request(original(" ", null)))).isFalse();
    assertThat(valid(request(original(null, null)))).isFalse();
  }

  @Test
  @DisplayName("SEARCHED는 trackId·artist·durationSeconds가 필수이고 길이는 1 이상이다")
  void searchedRequiredFields() {
    SetlistSongType t = SetlistSongType.SEARCHED;
    assertThat(valid(request(new SetlistSongRequest(t, "곡", null, "가수", 200, null)))).isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", null, 200, null)))).isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "가수", null, null)))).isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "가수", 0, null)))).isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "가수", 1, null)))).isTrue();
  }

  @Test
  @DisplayName("SEARCHED 제목·아티스트는 100자까지, 101자는 거절한다")
  void searchedLength() {
    SetlistSongType t = SetlistSongType.SEARCHED;
    assertThat(
            valid(
                request(
                    new SetlistSongRequest(t, "가".repeat(100), "id", "나".repeat(100), 1, null))))
        .isTrue();
    assertThat(valid(request(new SetlistSongRequest(t, "가".repeat(101), "id", "가수", 1, null))))
        .isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "나".repeat(101), 1, null))))
        .isFalse();
  }

  @Test
  @DisplayName("ORIGINAL은 trackId·albumImageUrl을 보내면 거절하고 길이·아티스트는 선택이다")
  void originalForbiddenFields() {
    SetlistSongType t = SetlistSongType.ORIGINAL;
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", null, null, null)))).isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", null, null, null, "https://img"))))
        .isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", null, null, 0, null)))).isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", null, "밴드", 252, null)))).isTrue();
  }

  @Test
  @DisplayName("ORIGINAL 제목은 50자, 아티스트는 30자까지다")
  void originalLength() {
    assertThat(valid(request(original("가".repeat(50), "나".repeat(30))))).isTrue();
    assertThat(valid(request(original("가".repeat(51), null)))).isFalse();
    assertThat(valid(request(original("곡", "나".repeat(31))))).isFalse();
  }

  @Test
  @DisplayName("ORIGINAL 제목·아티스트에 이모지나 줄바꿈이 있으면 거절하고 공백·특수문자는 허용한다")
  void originalForbiddenCharacters() {
    assertThat(valid(request(original("새벽의 노래 😀", null)))).isFalse();
    assertThat(valid(request(original("곡", "밴드 ❤️")))).isFalse();
    assertThat(valid(request(original("두 줄\n제목", null)))).isFalse();
    assertThat(valid(request(original("곡", "a\rb")))).isFalse();
    assertThat(valid(request(original("Shine ✨", null)))).isFalse();
    assertThat(valid(request(original("곡", "⭐ 밴드")))).isFalse();
    assertThat(valid(request(original("1⃣ 곡", null)))).isFalse();
    assertThat(valid(request(original("Don't Stop! (Live) - #1 & 2", "A.B. C")))).isTrue();
  }

  @Test
  @DisplayName("trackId는 영숫자만, 앨범 이미지 주소는 https만 받는다")
  void trackIdAndImageUrlFormat() {
    SetlistSongType t = SetlistSongType.SEARCHED;
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "../../evil", "가수", 1, null))))
        .isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "abc 123", "가수", 1, null)))).isFalse();
    assertThat(
            valid(request(new SetlistSongRequest(t, "곡", "4uLU6hMCjMI75M1A2tKUQC", "가수", 1, null))))
        .isTrue();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "가수", 1, "http://x/y.png"))))
        .isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "가수", 1, "javascript:alert(1)"))))
        .isFalse();
    assertThat(valid(request(new SetlistSongRequest(t, "곡", "id", "가수", 1, "https://i.scdn.co/a"))))
        .isTrue();
  }

  @Test
  @DisplayName("기호(★ ♪ ♥ © ™)는 이모지가 아니라 특수문자라서 자작곡 제목·아티스트에 쓸 수 있다")
  void originalAllowsSymbols() {
    assertThat(valid(request(original("Star ★ Night", "♪ 밴드")))).isTrue();
    assertThat(valid(request(original("♥ Love © 2026 ™", null)))).isTrue();
  }

  @Test
  @DisplayName("오류 필드 이름이 songs[인덱스]로 시작해 어느 곡인지 알 수 있다")
  void violationPathNamesTheSong() {
    List<String> paths =
        VALIDATOR.validate(request(searched(), original("가".repeat(51), null))).stream()
            .map(ConstraintViolation::getPropertyPath)
            .map(Object::toString)
            .toList();

    assertThat(paths).isNotEmpty().allMatch(path -> path.startsWith("songs[1]"));
  }
}
