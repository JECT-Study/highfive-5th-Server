package com.ject.highfive.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

public record PresignedUrlResponse(
    @Schema(
            description =
                "앱이 파일을 PUT으로 올릴 주소. Authorization 헤더 없이, Content-Type과 Content-Length는 "
                    + "요청 때 보낸 contentType(대소문자 포함)·fileSize와 같아야 한다 (다르면 S3가 거절)")
        String uploadUrl,
    @Schema(description = "업로드가 끝난 뒤 프로필·밴드·공연 저장 API에 넣을 파일 주소 (CloudFront)") String fileUrl,
    @Schema(
            description = "버킷 안 파일 경로. 피드 작성·수정 API의 imageFileKeys·attachments[].fileKey에 넣는다",
            example = "dev/feeds/files/12/3f2a9c1e-7b4d-4e8a-9f0b-1c2d3e4f5a6b.pdf")
        String fileKey,
    @Schema(description = "uploadUrl 만료 시각") LocalDateTime expiresAt) {}
