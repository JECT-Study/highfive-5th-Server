package com.ject.highfive.chat.dto;

import com.ject.highfive.chat.entity.ChatRoomType;
import com.ject.highfive.chat.entity.InquiryStatus;
import com.ject.highfive.chat.service.ChatBandSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ChatRoomDetailResponse(
    Long chatRoomId,
    @Schema(description = "INQUIRY 문의방(공고 문의·밴드 프로필 문의), CONCERT 공연 채팅방") ChatRoomType type,
    @Schema(description = "PENDING 대기 중, ACCEPTED 수락됨, REJECTED 거절됨. 공고 문의만 값이 있다")
        InquiryStatus inquiryStatus,
    @Schema(description = "공고 문의만 값이 있다. 문의방에서 null이면 밴드 프로필 문의") Long recruitPostId,
    @Schema(description = "공고 문의(공고의 공연)와 공연 채팅방만 값이 있다") Long concertId,
    String concertTitle,
    @Schema(description = "문의를 받은 밴드(공고 밴드 또는 프로필 밴드). 공연 채팅방은 null") BandResponse targetBand,
    @Schema(description = "문의한 밴드. 공연 채팅방은 null") BandResponse inquirerBand,
    @Schema(description = "방의 참여 밴드. 문의방은 두 밴드, 공연 채팅방은 지금 참여 중인 팀(라인업 순서, 삭제된 밴드 제외)")
        List<BandResponse> participantBands,
    @Schema(description = "방의 참여 밴드 중 내가 속한 밴드") List<Long> myBandIds,
    @Schema(
            description =
                "false면 입력창을 막는다. counterpartLeft가 false면 \"대표자만 메시지를 보낼 수 있어요\" 안내(공연 채팅방 팀원)")
        boolean canWrite,
    @Schema(description = "문의방에서 상대가 나갔는지. true면 \"상대가 채팅방을 나갔어요\"를 띄운다. 공연 채팅방은 늘 false")
        boolean counterpartLeft,
    @Schema(description = "수락하기·거절하기 버튼을 보여 줄지") boolean canAnswer,
    @Schema(description = "나가기를 보여 줄지. 공연 채팅방은 공연이 끝난 뒤에만 true") boolean canLeave,
    @Schema(description = "내가 마지막으로 읽은 메시지 ID. 아직 읽지 않았으면 null") Long myLastReadMessageId,
    @Schema(description = "내가 이 방의 알림을 껐는지") boolean muted,
    @Schema(description = "차단하기 대상 (\"OO밴드의 OO님을 차단할까요?\"). 공연 채팅방 등 차단할 수 없으면 null")
        BlockTargetResponse blockTarget) {

  public record BandResponse(Long bandId, String name, String profileImageUrl) {

    // 밴드 정보를 못 찾으면 id만 내려 준다
    public static BandResponse of(Long bandId, ChatBandSummary summary) {
      if (summary == null) {
        return new BandResponse(bandId, null, null);
      }
      return new BandResponse(bandId, summary.name(), summary.profileImageUrl());
    }
  }

  public record BlockTargetResponse(Long bandId, String bandName, Long userId, String nickname) {}
}
