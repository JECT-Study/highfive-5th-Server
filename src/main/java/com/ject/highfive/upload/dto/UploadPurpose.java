package com.ject.highfive.upload.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 업로드 용도. 저장 경로({환경}/{경로}/{회원 ID}/{무작위}.{확장자})와 받는 파일 형식·크기를 정한다.
// 밴드 사진·공연 포스터·피드 파일은 밴드·공연·글을 만들기 전에도 올리므로 올린 회원 기준으로 둔다
@Getter
@RequiredArgsConstructor
public enum UploadPurpose {
  USER_PROFILE("users/profile", UploadFileType.IMAGE),
  BAND_PROFILE("bands/profile", UploadFileType.IMAGE),
  BAND_PHOTO("bands/photos", UploadFileType.IMAGE),
  CONCERT_POSTER("concerts/poster", UploadFileType.IMAGE),
  FEED_IMAGE("feeds/images", UploadFileType.IMAGE),
  FEED_FILE("feeds/files", UploadFileType.FEED_FILE);

  private final String path;
  private final UploadFileType fileType;
}
