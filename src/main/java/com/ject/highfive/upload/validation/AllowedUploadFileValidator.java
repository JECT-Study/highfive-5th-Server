package com.ject.highfive.upload.validation;

import com.ject.highfive.upload.dto.PresignedUrlRequest;
import com.ject.highfive.upload.dto.UploadFileType;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class AllowedUploadFileValidator
    implements ConstraintValidator<AllowedUploadFile, PresignedUrlRequest> {

  @Override
  public boolean isValid(PresignedUrlRequest request, ConstraintValidatorContext context) {
    // 용도·형식·크기가 비어 있으면 각 필드의 @NotNull·@NotBlank가 알려 주므로 오류를 겹쳐 내지 않는다
    if (request == null || request.purpose() == null) {
      return true;
    }
    UploadFileType fileType = request.purpose().getFileType();
    boolean valid = true;
    context.disableDefaultConstraintViolation();
    String contentType = request.contentType();
    if (contentType != null && !contentType.isBlank() && !fileType.allows(contentType)) {
      addViolation(context, "contentType", fileType.getContentTypeMessage());
      valid = false;
    }
    Long fileSize = request.fileSize();
    if (fileSize != null && fileSize > fileType.getMaxFileSize()) {
      addViolation(context, "fileSize", fileType.getFileSizeMessage());
      valid = false;
    }
    return valid;
  }

  private static void addViolation(
      ConstraintValidatorContext context, String field, String message) {
    context
        .buildConstraintViolationWithTemplate(message)
        .addPropertyNode(field)
        .addConstraintViolation();
  }
}
