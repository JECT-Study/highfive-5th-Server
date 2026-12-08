package com.ject.highfive.concert.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ject.highfive.concert.entity.SetlistItem;
import com.ject.highfive.concert.entity.SetlistSongType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SetlistSongRequest(
    @Schema(description = "SEARCHED(음악 검색으로 넣은 곡) / ORIGINAL(직접 입력한 자작곡)")
        @NotNull(message = "곡 종류를 보내 주세요.")
        SetlistSongType type,
    @NotBlank(message = "곡 제목을 입력해 주세요.") String songTitle,
    @Schema(description = "SEARCHED만 필수. 곡 검색(1.9) 결과 값. ORIGINAL이면 보내지 않는다")
        @Size(max = 50, message = "trackId는 50자 이하여야 합니다.")
        @Pattern(regexp = "[A-Za-z0-9]+", message = "trackId는 영문과 숫자만 쓸 수 있습니다.")
        String trackId,
    @Schema(description = "SEARCHED는 필수(100자). ORIGINAL은 선택(30자)") String artist,
    @Schema(description = "곡 길이(초). SEARCHED만 필수, ORIGINAL은 선택")
        @Min(value = 1, message = "곡 길이는 1초 이상이어야 합니다.")
        Integer durationSeconds,
    @Schema(description = "곡 검색 결과 값 그대로. ORIGINAL이면 보내지 않는다")
        @Size(max = 500, message = "앨범 이미지 주소는 500자 이하여야 합니다.")
        @Pattern(regexp = "https://\\S+", message = "앨범 이미지 주소는 https 주소여야 합니다.")
        String albumImageUrl) {

  private static final int SEARCHED_MAX = 100;
  private static final int ORIGINAL_TITLE_MAX = 50;
  private static final int ORIGINAL_ARTIST_MAX = 30;
  // 이모지와 줄바꿈. ★ ♪ ♥ © ™ 같은 기호는 특수문자라 허용한다(\p{So}로 막으면 함께 막힌다).
  // 보조 평면 이모지 블록(U+1F000~1FAFF), 이모지 결합 문자(ZWJ·VS16·keycap), 기본이 이모지 표시인 BMP 문자만 막는다
  private static final String FORBIDDEN_TEXT =
      "(?s).*[\\r\\n\\x{1F000}-\\x{1FAFF}\\u200D\\uFE0F\\u20E3"
          + "\\u231A-\\u231B\\u23E9-\\u23EC\\u23F0\\u23F3\\u25FD-\\u25FE\\u2614-\\u2615"
          + "\\u2648-\\u2653\\u267F\\u2693\\u26A1\\u26AA-\\u26AB\\u26BD-\\u26BE\\u26C4-\\u26C5"
          + "\\u26CE\\u26D4\\u26EA\\u26F2-\\u26F3\\u26F5\\u26FA\\u26FD\\u2705\\u270A-\\u270B"
          + "\\u2728\\u274C\\u274E\\u2753-\\u2755\\u2757\\u2795-\\u2797\\u27B0\\u27BF"
          + "\\u2B1B-\\u2B1C\\u2B50\\u2B55].*";

  public SetlistItem toEntity(Long concertTeamId, int playOrder) {
    return SetlistItem.builder()
        .concertTeamId(concertTeamId)
        .songType(type)
        .songTitle(songTitle)
        .trackId(trackId)
        .artist(artist)
        .durationSeconds(durationSeconds)
        .albumImageUrl(albumImageUrl)
        .playOrder(playOrder)
        .build();
  }

  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "음악 검색 곡은 trackId, 아티스트, 곡 길이가 필요합니다.")
  public boolean isSearchedRequiredFieldsPresent() {
    return type != SetlistSongType.SEARCHED
        || (hasText(trackId) && hasText(artist) && durationSeconds != null);
  }

  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "음악 검색 곡의 제목과 아티스트는 100자 이하여야 합니다.")
  public boolean isSearchedLengthValid() {
    return type != SetlistSongType.SEARCHED
        || (within(songTitle, SEARCHED_MAX) && within(artist, SEARCHED_MAX));
  }

  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "직접 입력한 곡에는 trackId와 앨범 이미지를 보낼 수 없습니다.")
  public boolean isOriginalWithoutSpotifyFields() {
    return type != SetlistSongType.ORIGINAL || (trackId == null && albumImageUrl == null);
  }

  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "직접 입력한 곡의 제목은 50자, 아티스트는 30자 이하여야 합니다.")
  public boolean isOriginalLengthValid() {
    return type != SetlistSongType.ORIGINAL
        || (within(songTitle, ORIGINAL_TITLE_MAX) && within(artist, ORIGINAL_ARTIST_MAX));
  }

  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "직접 입력한 곡의 제목과 아티스트에는 이모지나 줄바꿈을 쓸 수 없습니다.")
  public boolean isOriginalTextAllowed() {
    return type != SetlistSongType.ORIGINAL || (allowed(songTitle) && allowed(artist));
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }

  private static boolean within(String value, int max) {
    return value == null || value.length() <= max;
  }

  private static boolean allowed(String value) {
    return value == null || !value.matches(FORBIDDEN_TEXT);
  }
}
