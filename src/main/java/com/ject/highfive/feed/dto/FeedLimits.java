package com.ject.highfive.feed.dto;

// 입력 한도 모음. 피드 첨부 한도(협의 3번)가 정해지면 이 값만 고친다. 사진 10장은 Figma, 링크 5개는 서버 임시값
public final class FeedLimits {

  public static final int TITLE_MAX = 100;
  public static final int BODY_MAX = 2000;
  public static final int IMAGE_MAX = 10;
  public static final int LINK_MAX = 5;
  public static final int LINK_URL_MAX = 500;
  public static final int FILE_KEY_MAX = 500;
  public static final int FILE_NAME_MAX = 255;
  public static final int COMMENT_BODY_MAX = 1000;
  public static final int BODY_PREVIEW_MAX = 100;

  private FeedLimits() {}
}
