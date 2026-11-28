package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.code.validation.CustomNameHolder;
import com.ject.highfive.code.validation.ValidCustomNames;
import com.ject.highfive.global.common.validation.EnumValue;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

// 코드는 문자열로 받는다: 없는 코드도 JSON 파싱 오류(COMMON_001)가 아니라 COMMON_004 + errors로 알려 주려고
@ValidCustomNames
public record BandCreateRequest(
    @Schema(description = "1~10자, 한글·영문·숫자만. 살아 있는 밴드끼리 중복 불가, 영문 대소문자 구분", example = "새벽세시")
        @NotBlank(message = "밴드 이름은 필수입니다.")
        @Size(max = Band.NAME_MAX_LENGTH, message = "밴드 이름은 10자 이하여야 합니다.")
        @Pattern(regexp = Band.NAME_REGEX, message = "밴드 이름은 한글·영문·숫자만 쓸 수 있습니다.")
        String name,
    @Schema(description = "코드 목록 조회 API의 GENRE 코드 (여러 개)", example = "[\"ROCK\", \"ETC\"]")
        @NotEmpty(message = "연주 장르를 1개 이상 골라 주세요.")
        List<
                @NotBlank(message = "장르 코드가 비어 있습니다.")
                @EnumValue(enumClass = GenreCode.class, message = "없는 장르 코드입니다.") String>
            genreCodes,
    @Schema(description = "코드 목록 조회 API의 POSITION 코드 (여러 개)", example = "[\"VOCAL\", \"DRUM\"]")
        @NotEmpty(message = "연주 포지션을 1개 이상 골라 주세요.")
        List<
                @NotBlank(message = "포지션 코드가 비어 있습니다.")
                @EnumValue(enumClass = PositionCode.class, message = "없는 포지션 코드입니다.") String>
            positionCodes,
    @Schema(
            description = "장르 \"기타\"(ETC) 직접 입력 값 (최대 10자). genreCodes에 ETC가 있을 때만 보내고 없으면 null",
            nullable = true,
            example = "시티팝")
        String genreCustomName,
    @Schema(
            description =
                "포지션 \"직접입력\"(CUSTOM) 값 (최대 10자). positionCodes에 CUSTOM이 있을 때만 보내고 없으면 null",
            nullable = true)
        String positionCustomName,
    @Schema(description = "코드 목록 조회 API의 CAREER_LEVEL 코드", example = "Y1_TO_3")
        @NotBlank(message = "연주 기간은 필수입니다.")
        @EnumValue(enumClass = CareerLevel.class, message = "없는 연주 기간 코드입니다.")
        String careerLevel,
    @Schema(description = "팀원 수 (1~20)", example = "4")
        @NotNull(message = "팀원 수는 필수입니다.")
        @Min(value = Band.MEMBER_COUNT_MIN, message = "팀원 수는 1~20명이어야 합니다.")
        @Max(value = Band.MEMBER_COUNT_MAX, message = "팀원 수는 1~20명이어야 합니다.")
        Integer memberCount,
    @Schema(description = "코드 목록 조회 API의 REGION 코드 (시·도)", example = "SEOUL")
        @NotBlank(message = "활동 지역은 필수입니다.")
        @EnumValue(enumClass = RegionCode.class, message = "없는 지역 코드입니다.")
        String regionCode,
    @Schema(description = "밴드 소개 (선택, 200자 이하). 비우면 null", nullable = true)
        @Size(max = Band.INTRODUCTION_MAX_LENGTH, message = "밴드 소개는 200자 이하여야 합니다.")
        String introduction,
    @Schema(description = "업로드 URL 발급 API로 올린 이미지의 fileUrl (500자 이하). 건너뛰면 null", nullable = true)
        @Size(max = Band.URL_MAX_LENGTH, message = "프로필 사진 주소는 500자 이하여야 합니다.")
        String profileImageUrl)
    implements CustomNameHolder {

  // 아래는 검증을 통과한 뒤에만 부른다
  public CareerLevel career() {
    return CareerLevel.valueOf(careerLevel);
  }

  public RegionCode region() {
    return RegionCode.valueOf(regionCode);
  }

  // 빈 소개·사진 주소는 입력하지 않은 것(null)으로 본다
  public String introductionOrNull() {
    return introduction == null || introduction.isBlank() ? null : introduction.trim();
  }

  public String profileImageUrlOrNull() {
    return profileImageUrl == null || profileImageUrl.isBlank() ? null : profileImageUrl;
  }
}
