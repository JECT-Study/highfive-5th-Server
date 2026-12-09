package com.ject.highfive.feed.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ject.highfive.feed.entity.FeedAttachment;
import com.ject.highfive.feed.entity.FeedLink;
import com.ject.highfive.feed.entity.FeedPost;
import com.ject.highfive.feed.entity.FeedVisibility;
import com.ject.highfive.upload.dto.UploadPurpose;
import com.ject.highfive.upload.validation.UploadedFileKey;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// API 명세 4.1 작성과 4.5 수정이 같은 본문이다(수정은 전체 교체)
// bandIds는 TEAM일 때만 쓴다. TEAM인데 비어 있는지는 아래 isBandIdsRequiredWhenTeam이, 내 밴드인지는 서비스가 본다
public record FeedWriteRequest(
    @Schema(description = "공지 여부", example = "false") @NotNull(message = "공지 여부는 필수입니다.")
        Boolean isNotice,
    @Schema(description = "공개 대상. ALL: 전체 참여 팀, TEAM: 고른 내 밴드만", example = "TEAM")
        @NotNull(message = "공개 대상은 필수입니다.")
        FeedVisibility visibility,
    @Schema(description = "TEAM일 때 공개할 내 밴드. ALL이면 보내도 무시하고 서버가 내 참여 밴드 전부로 채움", nullable = true)
        List<@NotNull(message = "밴드 ID가 비어 있습니다.") Long> bandIds,
    @Schema(description = "제목", example = "리허설 장소 공지")
        @NotBlank(message = "제목은 필수입니다.")
        @Size(max = FeedLimits.TITLE_MAX, message = "제목은 100자 이하여야 합니다.")
        String title,
    @Schema(description = "본문", example = "이번 주 토요일 리허설은 합주실에서 합니다.")
        @NotBlank(message = "본문은 필수입니다.")
        @Size(max = FeedLimits.BODY_MAX, message = "본문은 2000자 이하여야 합니다.")
        String body,
    @Schema(
            description = "사진 fileKey (업로드 URL 발급 API, 용도 FEED_IMAGE의 fileKey). 첫 번째가 목록 썸네일",
            nullable = true)
        @Size(max = FeedLimits.IMAGE_MAX, message = "사진은 10장까지 올릴 수 있습니다.")
        List<
                @NotBlank(message = "사진 fileKey는 필수입니다.")
                @Size(max = FeedLimits.FILE_KEY_MAX, message = "fileKey는 500자 이하여야 합니다.")
                @UploadedFileKey(
                    value = UploadPurpose.FEED_IMAGE,
                    message = "피드 사진 업로드(FEED_IMAGE)로 올린 파일만 쓸 수 있습니다.")
                String>
            imageFileKeys,
    @Schema(description = "첨부 파일 (최대 5개)", nullable = true)
        @Size(max = FeedLimits.FILE_MAX, message = "첨부 파일은 5개까지 올릴 수 있습니다.")
        List<@Valid @NotNull(message = "첨부 파일이 비어 있습니다.") Attachment> attachments,
    @Schema(description = "첨부 링크", nullable = true)
        @Size(max = FeedLimits.LINK_MAX, message = "링크는 5개까지 넣을 수 있습니다.")
        List<
                @NotBlank(message = "링크는 필수입니다.")
                @Size(max = FeedLimits.LINK_URL_MAX, message = "링크는 500자 이하여야 합니다.") String>
            linkUrls) {

  // 요청 모양 오류라 공연·멤버 확인보다 먼저 COMMON_004 + errors로 돌려준다.
  // 오류의 field는 메서드 이름에서 나와 bandIdsRequiredWhenTeam이다
  @JsonIgnore
  @Schema(hidden = true)
  @AssertTrue(message = "공개할 밴드를 하나 이상 골라 주세요.")
  public boolean isBandIdsRequiredWhenTeam() {
    return visibility != FeedVisibility.TEAM || (bandIds != null && !bandIds.isEmpty());
  }

  public record Attachment(
      @Schema(
              description = "업로드 URL 발급 API(용도 FEED_FILE)가 준 fileKey",
              example = "dev/feeds/files/12/3f2a9c1e-7b4d-4e8a-9f0b-1c2d3e4f5a6b.pdf")
          @NotBlank(message = "fileKey는 필수입니다.")
          @Size(max = FeedLimits.FILE_KEY_MAX, message = "fileKey는 500자 이하여야 합니다.")
          @UploadedFileKey(
              value = UploadPurpose.FEED_FILE,
              message = "피드 첨부 업로드(FEED_FILE)로 올린 파일만 쓸 수 있습니다.")
          String fileKey,
      @Schema(description = "화면에 보이는 파일 이름", example = "셋리스트.pdf")
          @NotBlank(message = "파일 이름은 필수입니다.")
          @Size(max = FeedLimits.FILE_NAME_MAX, message = "파일 이름은 255자 이하여야 합니다.")
          String fileName) {}

  // 서버가 정하는 값(공연, 작성자, 확정한 밴드)은 요청에 없어 인자로 받는다
  public FeedPost toEntity(Long concertId, Long authorUserId, Set<Long> bandIds) {
    return FeedPost.builder()
        .concertId(concertId)
        .authorUserId(authorUserId)
        .notice(isNotice)
        .visibility(visibility)
        .title(title)
        .body(body)
        .bandIds(bandIds)
        .attachments(attachmentEntities())
        .links(linkEntities())
        .build();
  }

  // 수정은 전체 교체다. 유지할 사진·첨부도 요청에 다시 실려 온다 (API 명세 4.5)
  public void applyTo(FeedPost feed, Set<Long> bandIds) {
    feed.update(isNotice, visibility, title, body, bandIds, attachmentEntities(), linkEntities());
  }

  // 사진이 먼저, 이어서 파일 순으로 번호를 매긴다. 안 보낸 목록(null)은 비어 있는 것으로 본다
  private List<FeedAttachment> attachmentEntities() {
    List<FeedAttachment> result = new ArrayList<>();
    if (imageFileKeys != null) {
      for (String fileKey : imageFileKeys) {
        result.add(FeedAttachment.image(fileKey, result.size()));
      }
    }
    if (attachments != null) {
      for (Attachment attachment : attachments) {
        result.add(FeedAttachment.file(attachment.fileKey(), attachment.fileName(), result.size()));
      }
    }
    return result;
  }

  private List<FeedLink> linkEntities() {
    List<FeedLink> result = new ArrayList<>();
    if (linkUrls != null) {
      for (String url : linkUrls) {
        result.add(FeedLink.of(url, result.size()));
      }
    }
    return result;
  }
}
