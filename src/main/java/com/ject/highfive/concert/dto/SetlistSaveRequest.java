package com.ject.highfive.concert.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record SetlistSaveRequest(
    @Schema(description = "곡 목록. 배열 순서가 곡 순서. 빈 배열이면 셋리스트를 비운다")
        @NotNull(message = "곡 목록을 보내 주세요.")
        @Size(max = SetlistSaveRequest.MAX_SONGS, message = "곡은 50곡까지 넣을 수 있습니다.")
        List<@NotNull(message = "곡 정보가 비어 있습니다.") @Valid SetlistSongRequest> songs) {

  // 협의할-점 2가 정해지면 이 값(과 위 메시지)만 바꾼다
  public static final int MAX_SONGS = 50;
}
