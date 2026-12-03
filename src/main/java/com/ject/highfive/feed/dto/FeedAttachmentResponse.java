package com.ject.highfive.feed.dto;

// sizeBytes는 업로드 연동이 크기를 채우기 전까지 항상 null이다
public record FeedAttachmentResponse(String fileKey, String fileName, String url, Long sizeBytes) {}
