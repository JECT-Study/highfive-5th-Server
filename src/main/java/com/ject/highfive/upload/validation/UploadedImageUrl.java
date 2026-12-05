package com.ject.highfive.upload.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 업로드 URL 발급 API로 올린 이미지 주소인지 검사한다: 설정한 CloudFront 주소(upload.public-base-url)와
// 이 환경의 경로(upload.key-prefix)로 시작하고, 그 뒤가 업로드 키 형식이어야 한다.
// null·빈 값은 통과(필수 여부는 다른 검증으로), 주소를 설정하지 않은 환경(로컬·저장소를 만들기 전)에서는 검사하지 않는다
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UploadedImageUrlValidator.class)
public @interface UploadedImageUrl {

  String message() default "업로드 URL 발급 API로 올린 이미지 주소만 쓸 수 있습니다.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
