package com.ject.highfive.concert.exception;

import com.ject.highfive.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ConcertErrorCode implements ErrorCode {
  CONCERT_NOT_FOUND(HttpStatus.NOT_FOUND, "CONCERT_001", "공연을 찾을 수 없습니다."),
  PERFORM_DATE_BEFORE_TODAY(HttpStatus.BAD_REQUEST, "CONCERT_002", "공연 날짜는 오늘 이후여야 합니다."),
  RECRUIT_TEAM_COUNT_BELOW_JOINED(
      HttpStatus.CONFLICT, "CONCERT_003", "모집 팀 수는 이미 합류한 팀 수보다 적을 수 없습니다."),
  // 피드 접두어(FEED)를 새로 둘지 협의 7번이 정해질 때까지 CONCERT로 묶는다 (API 명세 부록 B)
  FEED_NOT_FOUND(HttpStatus.NOT_FOUND, "CONCERT_004", "피드를 찾을 수 없습니다."),
  COMMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "CONCERT_005", "댓글을 찾을 수 없습니다."),
  SCHEDULE_NOT_FOUND(HttpStatus.NOT_FOUND, "CONCERT_006", "일정을 찾을 수 없습니다."),
  TEAM_NOT_PARTICIPATING(HttpStatus.NOT_FOUND, "CONCERT_007", "이 공연에 참여 중인 밴드가 아닙니다."),
  HOST_TEAM_NOT_REMOVABLE(HttpStatus.CONFLICT, "CONCERT_008", "주최 팀은 뺄 수 없습니다."),
  SELLING_CONCERT_NOT_DELETABLE(HttpStatus.CONFLICT, "CONCERT_009", "티켓 판매가 시작된 공연은 삭제할 수 없습니다."),
  PERFORM_TIME_INCOMPLETE(HttpStatus.BAD_REQUEST, "CONCERT_010", "공연 시작 시간과 종료 시간은 함께 입력해야 합니다."),
  PERFORM_DATE_BEFORE_RECRUIT_DEADLINE(
      HttpStatus.BAD_REQUEST, "CONCERT_011", "공연 날짜는 모집 공고 마감일보다 빠를 수 없습니다."),
  CONCERT_MODIFIED_BY_OTHER(
      HttpStatus.CONFLICT, "CONCERT_012", "다른 멤버가 먼저 공연 정보를 수정했습니다. 다시 불러온 뒤 수정해 주세요."),
  MUSIC_SEARCH_UNAVAILABLE(
      HttpStatus.SERVICE_UNAVAILABLE, "CONCERT_013", "곡 검색을 잠시 사용할 수 없습니다. 직접 입력해 주세요."),
  LINEUP_CHANGED(HttpStatus.CONFLICT, "CONCERT_014", "라인업이 바뀌었습니다. 다시 불러온 뒤 순서를 바꿔 주세요."),
  // 공연 날짜용 CONCERT_002와 메시지가 달라 따로 둔다
  SCHEDULE_DATE_BEFORE_TODAY(HttpStatus.BAD_REQUEST, "CONCERT_015", "일정 날짜는 오늘 이후여야 합니다."),
  // 끝난 공연의 셋리스트는 읽기만 된다. 저장을 받으면 지워야 하는 Spotify 곡 정보(D19)가 다시 생긴다
  SETLIST_CONCERT_ENDED(HttpStatus.CONFLICT, "CONCERT_016", "끝난 공연의 셋리스트는 수정할 수 없습니다."),
  // 끝난 공연은 읽기 전용이다 (#23, JECT-321). 셋리스트는 CONCERT_016으로 따로 막는다
  CONCERT_ENDED(HttpStatus.CONFLICT, "CONCERT_017", "끝난 공연은 수정할 수 없습니다.");

  private final HttpStatus status;
  private final String code;
  private final String message;
}
