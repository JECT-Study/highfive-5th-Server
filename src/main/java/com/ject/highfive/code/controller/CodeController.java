package com.ject.highfive.code.controller;

import com.ject.highfive.code.dto.CodeResponse;
import com.ject.highfive.code.dto.CodeType;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.DistrictCodes;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.global.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "공통", description = "코드 목록·이미지 업로드")
@RestController
@RequestMapping("/api/v1/codes")
public class CodeController {

  // 서버 enum이 원본이다. 앱은 화면에 name, 저장 API에 code를 쓴다
  private static final Map<CodeType, List<CodeResponse>> CODES =
      Map.of(
          CodeType.GENRE,
          Arrays.stream(GenreCode.values())
              .map(genre -> new CodeResponse(genre.name(), genre.getDisplayName()))
              .toList(),
          CodeType.POSITION,
          Arrays.stream(PositionCode.values())
              .map(position -> new CodeResponse(position.name(), position.getDisplayName()))
              .toList(),
          CodeType.REGION,
          Arrays.stream(RegionCode.values())
              .map(region -> new CodeResponse(region.name(), region.getDisplayName()))
              .toList(),
          CodeType.CAREER_LEVEL,
          Arrays.stream(CareerLevel.values())
              .map(level -> new CodeResponse(level.name(), level.getDisplayName()))
              .toList());

  @Operation(
      summary = "코드 목록 조회",
      description =
          "선택지의 코드와 표시 이름을 돌려준다. 화면에는 name, 저장 API에는 code를 쓴다.\n\n"
              + "- GENRE·POSITION: 개인 프로필·밴드의 장르·포지션. 기타(ETC)·직접입력(CUSTOM)을 고르면 "
              + "직접 입력 값을 함께 보낸다\n"
              + "- REGION: 밴드 활동 지역(시·도 16개) / CAREER_LEVEL: 밴드 연주 기간\n"
              + "- DISTRICT: region 파라미터로 고른 시·도의 시·군·구 (행정표준 5자리 코드). "
              + "맨 앞은 \"OO 전체\"(code ALL, 다른 구와 함께 고를 수 없음). 세종은 ALL만\n\n"
              + "에러: COMMON_004(types 누락·빈 값·알 수 없는 타입, DISTRICT인데 region이 없거나 없는 코드)")
  @GetMapping
  public ApiResponse<Map<CodeType, List<CodeResponse>>> getCodes(
      // ?types= 는 빈 목록으로, ?types=GENRE, 는 null 원소로 바인딩되므로 둘 다 막는다
      @Parameter(description = "가져올 코드 종류 (쉼표 구분)", example = "GENRE,POSITION")
          @RequestParam
          @NotEmpty(message = "코드 종류는 필수입니다.")
          List<@NotNull(message = "코드 종류가 비어 있습니다.") CodeType> types,
      @Parameter(
              description = "DISTRICT를 가져올 시·도 (REGION 코드). DISTRICT를 요청할 때만 필수",
              example = "SEOUL")
          @RequestParam(required = false)
          RegionCode region)
      throws MissingServletRequestParameterException {
    // region이 없으면(?region= 포함) 다른 파라미터 누락과 같은 COMMON_004 + errors[region]으로 알린다
    if (types.contains(CodeType.DISTRICT) && region == null) {
      throw new MissingServletRequestParameterException("region", RegionCode.class.getSimpleName());
    }
    Map<CodeType, List<CodeResponse>> codes = new EnumMap<>(CodeType.class);
    types.forEach(
        type -> codes.put(type, type == CodeType.DISTRICT ? districtsOf(region) : CODES.get(type)));
    return ApiResponse.success(codes);
  }

  private static List<CodeResponse> districtsOf(RegionCode region) {
    List<CodeResponse> districts = new ArrayList<>();
    districts.add(new CodeResponse(DistrictCodes.ALL, region.getDisplayName() + " 전체"));
    DistrictCodes.of(region).stream()
        .map(district -> new CodeResponse(district.code(), district.name()))
        .forEach(districts::add);
    return districts;
  }
}
