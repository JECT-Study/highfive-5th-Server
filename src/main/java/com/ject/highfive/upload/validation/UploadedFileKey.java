package com.ject.highfive.upload.validation;

import com.ject.highfive.upload.dto.UploadPurpose;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 업로드 URL 발급 API가 그 용도로 만든 키({환경}/{용도 경로}/...)인지 본다.
// CloudFront 주소(IMAGE_PUBLIC_BASE_URL)를 설정하지 않은 환경(로컬·테스트)에서는 검사하지 않는다
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UploadedFileKeyValidator.class)
public @interface UploadedFileKey {

  UploadPurpose value();

  String message() default "업로드 API로 올린 파일만 쓸 수 있습니다.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
