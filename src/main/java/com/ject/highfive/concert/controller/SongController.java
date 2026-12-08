package com.ject.highfive.concert.controller;

import com.ject.highfive.concert.dto.SongSearchResponse;
import com.ject.highfive.concert.service.SongSearchService;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "곡 검색", description = "셋리스트 곡 추가용 음악 검색")
@RestController
@RequiredArgsConstructor
public class SongController {

  private final SongSearchService songSearchService;

  @Operation(
      summary = "곡 검색",
      description =
          "서버가 Spotify를 대신 불러 곡 제목·아티스트로 검색한다. 관련도 순서로 최대 10곡, 페이징 없음. "
              + "결과가 없으면 songs는 빈 배열이다. 앨범 이미지가 없는 곡은 albumImageUrl이 null이다.\n\n"
              + "에러: COMMON_004(keyword 없음·공백뿐·50자 초과), "
              + "CONCERT_013(검색 서비스 사용 불가, 앱은 직접 입력으로 안내)")
  @GetMapping("/api/v1/songs")
  public ApiResponse<SongSearchResponse> search(
      @Parameter(description = "곡 제목이나 아티스트(최대 50자)")
          @RequestParam
          @NotBlank(message = "검색어를 입력해 주세요.")
          @Size(max = 50, message = "검색어는 50자 이하여야 합니다.")
          String keyword) {
    return ApiResponse.success(songSearchService.search(keyword));
  }
}
