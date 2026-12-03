package com.ject.highfive.feed.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// fileKey → 공개 URL. 사진·첨부가 모두 키로 저장돼 목록 썸네일·상세 사진·상세 첨부가 같이 쓴다
@Component
public class FeedFileUrlResolver {

  private final String baseUrl;

  public FeedFileUrlResolver(@Value("${highfive.media.base-url:}") String baseUrl) {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
  }

  public String resolve(String fileKey) {
    return baseUrl + "/" + fileKey;
  }
}
