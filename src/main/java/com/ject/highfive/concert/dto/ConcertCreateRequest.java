package com.ject.highfive.concert.dto;

import com.ject.highfive.code.validation.GenreCustomNameHolder;
import com.ject.highfive.code.validation.ValidGenreCustomName;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.global.common.validation.LinkPatterns;
import com.ject.highfive.global.common.validation.PlaceCoordinatesHolder;
import com.ject.highfive.global.common.validation.ValidPlaceCoordinates;
import com.ject.highfive.upload.validation.UploadedImageUrl;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// API 명세 1.1. 미정인 선택 값은 null. 시작·종료 시간 짝과 날짜는 오류 코드가 따로라 서비스에서 본다
// 필드나 검증을 바꾸면 ConcertUpdateRequest도 같이 바꾼다
@ValidGenreCustomName
@ValidPlaceCoordinates
public record ConcertCreateRequest(
    @Schema(description = "주최할 밴드 ID", example = "3") @NotNull(message = "주최 밴드는 필수입니다.")
        Long bandId,
    @Schema(description = "공연 제목", example = "겨울 합동공연")
        @NotBlank(message = "공연 제목은 필수입니다.")
        @Size(max = 30, message = "공연 제목은 30자 이하여야 합니다.")
        String title,
    @Schema(description = "연주 장르 코드 (중복은 하나로 합침)", example = "[\"ROCK\", \"INDIE\"]")
        @NotEmpty(message = "연주 장르를 하나 이상 골라 주세요.")
        List<@NotNull(message = "연주 장르가 비어 있습니다.") Genre> genres,
    @Schema(
            description =
                "장르 \"기타\"(ETC) 직접 입력 값 (최대 10자, 한글·영문·숫자). genres에 ETC가 있을 때만 보내고 없으면 null",
            example = "시티팝",
            nullable = true)
        String genreCustomName,
    @Schema(description = "모집할 팀 수 (주최 팀 제외)", example = "3")
        @NotNull(message = "모집 팀 수는 필수입니다.")
        @Min(value = 1, message = "모집 팀 수는 1 이상이어야 합니다.")
        Integer recruitTeamCount,
    @Schema(description = "공연 날짜. null이면 미정", example = "2026-12-20", nullable = true)
        LocalDate performDate,
    @Schema(description = "시작 시간. endTime과 함께 보내거나 함께 null", example = "19:00:00", nullable = true)
        LocalTime startTime,
    @Schema(description = "종료 시간. 자정을 넘길 수 있음", example = "21:00:00", nullable = true)
        LocalTime endTime,
    @Schema(description = "장소명", example = "홍대 롤링홀", nullable = true)
        @Size(max = 100, message = "장소명은 100자 이하여야 합니다.")
        String place,
    @Schema(description = "장소 주소", example = "서울 마포구 어울마당로 35", nullable = true)
        @Size(max = 200, message = "장소 주소는 200자 이하여야 합니다.")
        String address,
    @Schema(description = "지역 코드", example = "SEOUL", nullable = true)
        @Size(max = 50, message = "지역 코드는 50자 이하여야 합니다.")
        String region,
    @Schema(
            description = "장소 위도(카카오 y). longitude와 함께 보내거나 함께 null",
            example = "37.5546",
            nullable = true)
        @DecimalMin(value = "-90", message = "위도는 -90 이상이어야 합니다.")
        @DecimalMax(value = "90", message = "위도는 90 이하여야 합니다.")
        BigDecimal latitude,
    @Schema(
            description = "장소 경도(카카오 x). latitude와 함께 보내거나 함께 null",
            example = "126.9238",
            nullable = true)
        @DecimalMin(value = "-180", message = "경도는 -180 이상이어야 합니다.")
        @DecimalMax(value = "180", message = "경도는 180 이하여야 합니다.")
        BigDecimal longitude,
    @Schema(description = "전체 대관비(원)", example = "500000", nullable = true)
        @PositiveOrZero(message = "대관비는 0원 이상이어야 합니다.")
        Integer rentalFee,
    @Schema(
            description = "업로드 URL 발급 API(용도 CONCERT_POSTER)로 올린 이미지의 fileUrl (http(s)만)",
            nullable = true)
        @Size(max = 500, message = "포스터 주소는 500자 이하여야 합니다.")
        @Pattern(
            regexp = LinkPatterns.OPTIONAL_LINK,
            message = "포스터 주소는 http:// 또는 https://로 시작해야 합니다.")
        @UploadedImageUrl
        String posterImageUrl)
    implements GenreCustomNameHolder, PlaceCoordinatesHolder {

  @Override
  public List<String> genreCodes() {
    return Genre.namesOf(genres);
  }

  // 요청 값을 그대로 옮겨 새 공연을 만든다. 주최 밴드는 bandId
  public Concert toEntity(Long userId) {
    return Concert.builder()
        .hostBandId(bandId)
        .createdBy(userId)
        .title(title)
        .recruitTeamCount(recruitTeamCount)
        .performDate(performDate)
        .startTime(startTime)
        .endTime(endTime)
        .place(place)
        .address(address)
        .region(region)
        .latitude(latitude)
        .longitude(longitude)
        .rentalFee(rentalFee)
        .posterImageUrl(posterImageUrl)
        .genres(genres)
        .genreCustomName(trimmedGenreCustomName())
        .build();
  }
}
