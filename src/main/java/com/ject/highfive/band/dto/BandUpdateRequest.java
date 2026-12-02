package com.ject.highfive.band.dto;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandSnsLink;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.code.validation.CustomNameHolder;
import com.ject.highfive.code.validation.DistrictHolder;
import com.ject.highfive.code.validation.ValidCustomNames;
import com.ject.highfive.code.validation.ValidDistricts;
import com.ject.highfive.global.common.validation.EnumValue;
import com.ject.highfive.global.common.validation.LinkPatterns;
import com.ject.highfive.upload.validation.UploadedImageUrl;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

// 밴드 프로필 수정 (#50): 화면의 저장 버튼 한 번에 모든 항목을 보내 통째로 바꾼다.
// 기본 정보 검증은 밴드 생성(BandCreateRequest)과 같고, SNS·사진·영상 목록이 더해진다
@ValidCustomNames
@ValidDistricts
public record BandUpdateRequest(
    @Schema(description = "최대 20자, 한글·영문·숫자·공백만 (공백만은 불가). 앞뒤 공백은 지우고 저장", example = "새벽 세시")
        @NotBlank(message = "밴드 이름은 필수입니다.")
        @Size(max = Band.NAME_MAX_LENGTH, message = "밴드 이름은 20자 이하여야 합니다.")
        @Pattern(regexp = Band.NAME_REGEX, message = "밴드 이름은 한글·영문·숫자·공백만 쓸 수 있습니다.")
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
            nullable = true)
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
    @Schema(description = "팀원 수 (1~99)", example = "4")
        @NotNull(message = "팀원 수는 필수입니다.")
        @Min(value = Band.MEMBER_COUNT_MIN, message = "팀원 수는 1~99명이어야 합니다.")
        @Max(value = Band.MEMBER_COUNT_MAX, message = "팀원 수는 1~99명이어야 합니다.")
        Integer memberCount,
    @Schema(description = "코드 목록 조회 API의 REGION 코드 (시·도)", example = "SEOUL")
        @NotBlank(message = "활동 지역은 필수입니다.")
        @EnumValue(enumClass = RegionCode.class, message = "없는 지역 코드입니다.")
        String regionCode,
    @Schema(
            description =
                "코드 목록 조회 API의 DISTRICT 코드(regionCode의 시·군·구, 여러 개). "
                    + "\"OO 전체\"는 ALL 하나만 보낸다. 시·도를 바꾸면 그 시·도의 값으로 함께 보낸다",
            example = "[\"11440\", \"11410\"]")
        @NotEmpty(message = "활동 지역의 시·군·구를 1개 이상 골라 주세요.")
        List<@NotBlank(message = "시·군·구 코드가 비어 있습니다.") String> districtCodes,
    @Schema(description = "밴드 소개 (필수, 200자 이하). 앞뒤 공백은 지우고 저장")
        @NotBlank(message = "밴드 소개는 필수입니다.")
        @Size(max = Band.INTRODUCTION_MAX_LENGTH, message = "밴드 소개는 200자 이하여야 합니다.")
        String introduction,
    @Schema(description = "대표 사진 주소 (500자 이하, http(s)만). 지우려면 null", nullable = true)
        @Size(max = Band.URL_MAX_LENGTH, message = "프로필 사진 주소는 500자 이하여야 합니다.")
        @Pattern(
            regexp = LinkPatterns.OPTIONAL_LINK,
            message = "프로필 사진 주소는 http:// 또는 https://로 시작해야 합니다.")
        @UploadedImageUrl
        String profileImageUrl,
    @Schema(description = "SNS 링크 (표시 순서, 최대 5개, http(s)만). 없으면 빈 배열이나 null", nullable = true)
        @Size(max = BandSnsLink.MAX_COUNT, message = "SNS 링크는 5개까지 등록할 수 있습니다.")
        List<
                @NotBlank(message = "SNS 링크가 비어 있습니다.")
                @Size(max = Band.URL_MAX_LENGTH, message = "SNS 링크는 500자 이하여야 합니다.")
                @Pattern(
                    regexp = LinkPatterns.LINK,
                    message = "SNS 링크는 http:// 또는 https://로 시작해야 합니다.")
                String>
            snsLinks,
    @Schema(
            description =
                "사진 주소 (표시 순서, 최대 10장, http(s)만). 업로드 URL 발급 API로 올린 fileUrl. 없으면 빈 배열이나 null",
            nullable = true)
        @Size(max = BandMedia.MAX_PHOTOS, message = "사진은 10장까지 등록할 수 있습니다.")
        List<
                @NotBlank(message = "사진 주소가 비어 있습니다.")
                @Size(max = Band.URL_MAX_LENGTH, message = "사진 주소는 500자 이하여야 합니다.")
                @Pattern(
                    regexp = LinkPatterns.LINK,
                    message = "사진 주소는 http:// 또는 https://로 시작해야 합니다.")
                @UploadedImageUrl String>
            photos,
    @Schema(
            description = "영상 링크 (표시 순서, 최대 5개, http(s)만, 파일 업로드 없음). 없으면 빈 배열이나 null",
            nullable = true)
        @Size(max = BandMedia.MAX_VIDEOS, message = "영상 링크는 5개까지 등록할 수 있습니다.")
        List<
                @NotBlank(message = "영상 링크가 비어 있습니다.")
                @Size(max = Band.URL_MAX_LENGTH, message = "영상 링크는 500자 이하여야 합니다.")
                @Pattern(
                    regexp = LinkPatterns.LINK,
                    message = "영상 링크는 http:// 또는 https://로 시작해야 합니다.")
                String>
            videos)
    implements CustomNameHolder, DistrictHolder {

  // 아래는 검증을 통과한 뒤에만 부른다
  public CareerLevel career() {
    return CareerLevel.valueOf(careerLevel);
  }

  public RegionCode region() {
    return RegionCode.valueOf(regionCode);
  }

  public String trimmedName() {
    return name.trim();
  }

  public String trimmedIntroduction() {
    return introduction.trim();
  }

  public String profileImageUrlOrNull() {
    return profileImageUrl == null || profileImageUrl.isBlank() ? null : profileImageUrl;
  }

  // 목록을 보내지 않으면(null) 모두 지운 것으로 본다
  public List<String> snsLinksOrEmpty() {
    return snsLinks == null ? List.of() : snsLinks;
  }

  public List<String> photosOrEmpty() {
    return photos == null ? List.of() : photos;
  }

  public List<String> videosOrEmpty() {
    return videos == null ? List.of() : videos;
  }
}
