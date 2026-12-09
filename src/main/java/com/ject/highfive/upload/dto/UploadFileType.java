package com.ject.highfive.upload.dto;

import java.util.Locale;
import java.util.Map;
import lombok.Getter;

// 업로드 용도별 파일 형식·크기 규칙과 저장 확장자.
// 사진은 이미지면 형식 제한 없이 10MB (12/1 PM 확정), 피드 첨부는 문서·이미지·음원 20MB (JECT-317)
@Getter
public enum UploadFileType {
  IMAGE(10L * 1024 * 1024, "이미지 파일만 올릴 수 있습니다.", "사진은 10MB 이하여야 합니다."),
  FEED_FILE(20L * 1024 * 1024, "PDF·문서·이미지·음원 파일만 첨부할 수 있습니다.", "첨부 파일은 20MB 이하여야 합니다.");

  // 자주 쓰는 이미지 형식의 확장자. 목록에 없는 이미지 형식은 확장자 없이 저장한다 (Content-Type으로 구분)
  private static final Map<String, String> IMAGE_EXTENSIONS =
      Map.of(
          "image/jpeg", ".jpg",
          "image/jpg", ".jpg",
          "image/png", ".png",
          "image/gif", ".gif",
          "image/webp", ".webp",
          "image/heic", ".heic",
          "image/heif", ".heif",
          "image/bmp", ".bmp");

  // 피드 첨부로 받는 문서·음원 형식과 저장 확장자 (이미지는 IMAGE_EXTENSIONS를 함께 쓴다)
  private static final Map<String, String> FEED_FILE_EXTENSIONS =
      Map.ofEntries(
          Map.entry("application/pdf", ".pdf"),
          Map.entry("application/msword", ".doc"),
          Map.entry(
              "application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx"),
          Map.entry("application/vnd.ms-excel", ".xls"),
          Map.entry("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", ".xlsx"),
          Map.entry("application/vnd.ms-powerpoint", ".ppt"),
          Map.entry(
              "application/vnd.openxmlformats-officedocument.presentationml.presentation", ".pptx"),
          Map.entry("application/x-hwp", ".hwp"),
          Map.entry("application/haansofthwp", ".hwp"),
          Map.entry("application/vnd.hancom.hwp", ".hwp"),
          Map.entry("application/vnd.hancom.hwpx", ".hwpx"),
          Map.entry("application/hwp+zip", ".hwpx"),
          Map.entry("text/plain", ".txt"),
          // 음원은 기기·파일 선택기마다 MIME 별칭이 달라 흔한 별칭을 함께 받는다
          Map.entry("audio/mpeg", ".mp3"),
          Map.entry("audio/mp3", ".mp3"),
          Map.entry("audio/mp4", ".m4a"),
          Map.entry("audio/x-m4a", ".m4a"),
          Map.entry("audio/aac", ".aac"),
          Map.entry("audio/x-aac", ".aac"),
          Map.entry("audio/wav", ".wav"),
          Map.entry("audio/x-wav", ".wav"),
          Map.entry("audio/wave", ".wav"),
          Map.entry("audio/vnd.wave", ".wav"));

  private final long maxFileSize;
  private final String contentTypeMessage;
  private final String fileSizeMessage;

  UploadFileType(long maxFileSize, String contentTypeMessage, String fileSizeMessage) {
    this.maxFileSize = maxFileSize;
    this.contentTypeMessage = contentTypeMessage;
    this.fileSizeMessage = fileSizeMessage;
  }

  public boolean allows(String contentType) {
    String normalized = normalize(contentType);
    boolean image = normalized.matches("image/[a-z0-9.+-]+");
    return switch (this) {
      case IMAGE -> image;
      case FEED_FILE -> image || FEED_FILE_EXTENSIONS.containsKey(normalized);
    };
  }

  // 저장 키 끝에 붙일 확장자. 모르는 형식은 빈 문자열
  public String extensionOf(String contentType) {
    String normalized = normalize(contentType);
    String extension = IMAGE_EXTENSIONS.get(normalized);
    if (extension == null && this == FEED_FILE) {
      extension = FEED_FILE_EXTENSIONS.get(normalized);
    }
    return extension == null ? "" : extension;
  }

  // 대소문자만 무시한다. 앞뒤 공백·개행이 붙은 값은 어느 목록에도 맞지 않아 거절된다
  // (S3 서명에는 요청 원문이 그대로 들어가므로 다듬어서 통과시키지 않는다)
  private static String normalize(String contentType) {
    return contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
  }
}
