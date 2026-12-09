package com.ject.highfive.upload.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

// 업로드 용도에 맞는 파일 형식·크기인지 본다. 틀리면 contentType·fileSize 필드 오류로 알려 준다
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = AllowedUploadFileValidator.class)
public @interface AllowedUploadFile {

  String message() default "업로드할 수 없는 파일입니다.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
