package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatRoomType;
import com.ject.highfive.chat.entity.InquiryStatus;
import com.ject.highfive.chat.service.ChatBandSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ChatRoomDetailResponse(
    Long chatRoomId,
    ChatRoomType type,
    @Schema(description = "PENDING 대기 중, ACCEPTED 수락됨, REJECTED 거절됨") InquiryStatus inquiryStatus,
    Long recruitPostId,
    Long concertId,
    String concertTitle,
    @Schema(description = "공고를 올린 밴드") BandResponse targetBand,
    @Schema(description = "문의한 밴드") BandResponse inquirerBand,
    @Schema(description = "이 방의 두 밴드 중 내가 속한 밴드") List<Long> myBandIds,
    @Schema(description = "false면 입력창 대신 \"대표자만 메시지를 보낼 수 있어요\" 안내") boolean canWrite,
    @Schema(description = "수락하기·거절하기 버튼을 보여 줄지") boolean canAnswer,
    @Schema(description = "내가 마지막으로 읽은 메시지 ID. 아직 읽지 않았으면 null") Long myLastReadMessageId) {

  public record BandResponse(Long bandId, String name, String profileImageUrl) {

    // 밴드 정보를 못 찾으면 id만 내려 준다
    public static BandResponse of(Long bandId, ChatBandSummary summary) {
      if (summary == null) {
        return new BandResponse(bandId, null, null);
      }
      return new BandResponse(bandId, summary.name(), summary.profileImageUrl());
    }
  }
}
