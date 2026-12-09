package com.ject.highfive.upload.dto;

import com.ject.highfive.upload.validation.AllowedUploadFile;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// 형식·크기는 용도마다 달라 @AllowedUploadFile이 contentType·fileSize 필드 오류로 알려 준다.
// 사진 용도: 이미지 10MB 이하 / FEED_FILE: PDF·문서·이미지·음원 20MB 이하
@AllowedUploadFile
public record PresignedUrlRequest(
    @Schema(description = "업로드 용도", example = "USER_PROFILE") @NotNull(message = "업로드 용도는 필수입니다.")
        UploadPurpose purpose,
    @Schema(
            description =
                "파일 형식. 사진 용도는 image/*, FEED_FILE은 PDF·문서(doc·xls·ppt·hwp·txt)·이미지·음원"
                    + "(mp3·m4a·aac·wav). 업로드(PUT) 때 Content-Type을 대소문자까지 이 값과 똑같이 보낸다",
            example = "image/jpeg")
        @NotBlank(message = "파일 형식은 필수입니다.")
        String contentType,
    @Schema(description = "파일 크기 (바이트). 사진 10MB, FEED_FILE 20MB 이하", example = "1048576")
        @NotNull(message = "파일 크기는 필수입니다.")
        @Positive(message = "파일 크기는 1바이트 이상이어야 합니다.")
        Long fileSize) {}
