package com.ject.highfive.code.validation;

import com.ject.highfive.code.entity.DistrictCodes;
import com.ject.highfive.code.entity.RegionCode;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

// 시·군·구 규칙 (결정 BE-DEC-94): 고른 시·도에 속한 코드만, "OO 전체"(ALL)는 다른 구와 함께 고를 수 없다.
// 시·도 코드가 없거나 틀렸고, 목록이 비었거나 빈 원소가 있으면 각 필드의 검증이 따로 알려 주므로 여기서는 넘긴다
class DistrictsValidator implements ConstraintValidator<ValidDistricts, DistrictHolder> {

  private static final String FIELD = "districtCodes";

  @Override
  public boolean isValid(DistrictHolder request, ConstraintValidatorContext context) {
    RegionCode region = regionOrNull(request.regionCode());
    List<String> codes = request.districtCodes();
    if (region == null
        || codes == null
        || codes.isEmpty()
        || codes.stream().anyMatch(code -> code == null || code.isBlank())) {
      return true;
    }
    context.disableDefaultConstraintViolation();
    if (!codes.stream().allMatch(code -> DistrictCodes.belongsTo(region, code))) {
      return reject(context, region.getDisplayName() + "에 없는 시·군·구 코드가 있습니다.");
    }
    boolean hasAll = codes.contains(DistrictCodes.ALL);
    boolean hasDistrict = codes.stream().anyMatch(code -> !DistrictCodes.ALL.equals(code));
    if (hasAll && hasDistrict) {
      return reject(context, region.getDisplayName() + " 전체는 다른 시·군·구와 함께 고를 수 없습니다.");
    }
    return true;
  }

  private static RegionCode regionOrNull(String code) {
    return Arrays.stream(RegionCode.values())
        .filter(region -> Objects.equals(region.name(), code))
        .findFirst()
        .orElse(null);
  }

  private static boolean reject(ConstraintValidatorContext context, String message) {
    context
        .buildConstraintViolationWithTemplate(message)
        .addPropertyNode(FIELD)
        .addConstraintViolation();
    return false;
  }
}
