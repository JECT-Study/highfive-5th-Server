package com.ject.highfive.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

// 사진은 1장당 10MB 이하, 이미지면 형식 제한 없음 (12/1 PM 확정)
public record PresignedUrlRequest(
    @Schema(description = "업로드 용도", example = "USER_PROFILE") @NotNull(message = "업로드 용도는 필수입니다.")
        UploadPurpose purpose,
    @Schema(description = "파일 형식 (image/로 시작)", example = "image/jpeg")
        @NotBlank(message = "파일 형식은 필수입니다.")
        @Pattern(regexp = CONTENT_TYPE_REGEX, message = "이미지 파일만 올릴 수 있습니다.")
        String contentType,
    @Schema(description = "파일 크기 (바이트, 10MB 이하)", example = "1048576")
        @NotNull(message = "파일 크기는 필수입니다.")
        @Positive(message = "파일 크기는 1바이트 이상이어야 합니다.")
        @Max(value = MAX_FILE_SIZE, message = "사진은 10MB 이하여야 합니다.")
        Long fileSize) {

  public static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
  static final String CONTENT_TYPE_REGEX = "^image/[a-zA-Z0-9.+-]+$";
}
