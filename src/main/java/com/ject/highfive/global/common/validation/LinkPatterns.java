package com.ject.highfive.global.common.validation;

// 사진·SNS·영상처럼 다른 회원 화면에 링크로 뜨는 주소의 형식 (@Pattern의 regexp로 쓴다).
// http·https만 받아 javascript:·data: 같은 주소가 저장되지 않게 한다. 스킴 뒤에는 호스트가 바로 와야 하고
// (https:///x, https://?a 거절), 공백·유니코드 공백·제어문자는 받지 않는다.
// 우리 이미지 저장소(CloudFront) 주소로만 제한하는 검사는 S3 구성(JECT-247) 뒤에 따로 한다
public final class LinkPatterns {

  // 반드시 값이 있는 링크 (목록의 원소 등)
  public static final String LINK =
      "^(?i)https?://[^\\s\\p{Z}\\p{Cntrl}/?#][^\\s\\p{Z}\\p{Cntrl}]*$";

  // 비울 수 있는 링크 (대표 사진 등): 빈 문자열은 없는 것(null)으로 보고, 값이 있으면 LINK와 같다
  public static final String OPTIONAL_LINK =
      "^(?:|(?i)https?://[^\\s\\p{Z}\\p{Cntrl}/?#][^\\s\\p{Z}\\p{Cntrl}]*)$";

  private LinkPatterns() {}
}
