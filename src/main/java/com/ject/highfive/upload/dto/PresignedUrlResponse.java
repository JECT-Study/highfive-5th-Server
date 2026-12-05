package com.ject.highfive.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record PresignedUrlResponse(
    @Schema(
            description =
                "앱이 파일을 PUT으로 올릴 주소. Authorization 헤더 없이, Content-Type과 Content-Length는 "
                    + "요청 때 보낸 contentType(대소문자 포함)·fileSize와 같아야 한다 (다르면 S3가 거절)")
        String uploadUrl,
    @Schema(description = "업로드가 끝난 뒤 프로필·밴드 저장 API에 넣을 이미지 주소 (CloudFront)") String fileUrl,
    @Schema(description = "uploadUrl 만료 시각") LocalDateTime expiresAt) {}
