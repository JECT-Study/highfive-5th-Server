package com.ject.highfive.upload.controller;

import com.ject.highfive.global.common.response.ApiResponse;
import com.ject.highfive.upload.dto.PresignedUrlRequest;
import com.ject.highfive.upload.dto.PresignedUrlResponse;
import com.ject.highfive.upload.service.UploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "공통", description = "코드 목록·이미지 업로드")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/uploads")
public class UploadController {

  private final UploadService uploadService;

  @Operation(
      summary = "이미지·파일 업로드 URL 발급",
      description =
          "앱이 S3에 직접 올릴 임시 업로드 주소(presigned URL, 5분)와 다 올린 뒤 저장 API에 넣을 파일 주소·키를 준다.\n\n"
              + "- purpose: USER_PROFILE(개인 프로필 사진) / BAND_PROFILE(밴드 대표 사진) / BAND_PHOTO(밴드 사진)"
              + " / CONCERT_POSTER(공연 포스터) / FEED_IMAGE(피드 사진) / FEED_FILE(피드 첨부 파일)\n"
              + "- 사진 용도(FEED_IMAGE 포함): 이미지(image/...)만, 1장당 10MB 이하\n"
              + "- FEED_FILE: PDF·문서(doc·xls·ppt·hwp·txt)·이미지·음원(mp3·m4a·aac·wav), 20MB 이하\n"
              + "- 앱은 uploadUrl로 PUT 요청을 보내고, Content-Type과 Content-Length를 요청 때의 "
              + "contentType·fileSize와 같게 맞춘다(다르면 S3가 거절). Authorization 헤더는 넣지 않는다\n"
              + "- 업로드에 성공하면 fileUrl을 프로필·밴드·공연 저장 API에, "
              + "fileKey를 피드 작성·수정의 imageFileKeys·attachments[].fileKey에 넣는다\n\n"
              + "에러: COMMON_004(용도·형식·크기)\n\n"
              + "dev 서버에 이미지 저장소를 만들기 전에는 가짜 주소(example.com)를 준다")
  @PostMapping("/presigned-url")
  public ApiResponse<PresignedUrlResponse> issuePresignedUrl(
      @AuthenticationPrincipal Long userId, @RequestBody @Valid PresignedUrlRequest request) {
    return ApiResponse.success(uploadService.issue(userId, request));
  }
}
