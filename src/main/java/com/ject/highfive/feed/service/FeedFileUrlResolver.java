package com.ject.highfive.feed.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// fileKey → 공개 URL. 사진·첨부가 모두 키로 저장돼 목록 썸네일·상세 사진·상세 첨부가 같이 쓴다.
// 기준 주소는 업로드와 같은 CloudFront 주소(IMAGE_PUBLIC_BASE_URL)이고 fileKey에 환경 경로가 들어 있다
@Component
public class FeedFileUrlResolver {

  private final String baseUrl;

  public FeedFileUrlResolver(@Value("${highfive.media.base-url:}") String baseUrl) {
    // 업로드 설정(UploadProperties.publicBaseUrlOrNull)과 같이 앞뒤 공백과 끝의 /를 모두 뗀다
    this.baseUrl = baseUrl == null ? "" : baseUrl.strip().replaceAll("/+$", "");
  }

  public String resolve(String fileKey) {
    return baseUrl + "/" + fileKey;
  }
}
