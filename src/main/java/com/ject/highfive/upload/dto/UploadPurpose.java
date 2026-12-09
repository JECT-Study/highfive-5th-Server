package com.ject.highfive.upload.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 업로드 용도. 저장 경로를 정한다 ({환경}/{경로}/{회원 ID}/{무작위}.{확장자}).
// 밴드 사진·공연 포스터는 밴드·공연을 만들기 전에도 올리므로 밴드·공연 ID가 아니라 올린 회원 기준으로 둔다
@Getter
@RequiredArgsConstructor
public enum UploadPurpose {
  USER_PROFILE("users/profile"),
  BAND_PROFILE("bands/profile"),
  BAND_PHOTO("bands/photos"),
  CONCERT_POSTER("concerts/poster");

  private final String path;
}
