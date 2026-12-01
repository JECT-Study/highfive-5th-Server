package com.ject.highfive.concert.service;

import static com.ject.highfive.support.TestClock.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.concert.dto.ConcertDetailResponse;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import com.ject.highfive.recruit.entity.TeamType;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ConcertQueryServiceTest {

  private static final Long CONCERT_ID = 12L;
  private static final Long USER_ID = 10L;
  private static final Long HOST_BAND_ID = 3L;

  @Mock ConcertRepository concertRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock RecruitPostRepository recruitPostRepository;
  @Mock TempPermissionChecker tempPermissionChecker;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks ConcertQueryService service;

  private Concert givenConcert() {
    Concert concert =
        Concert.builder()
            .hostBandId(HOST_BAND_ID)
            .createdBy(1L)
            .title("겨울 합동공연")
            .recruitTeamCount(3)
            .performDate(LocalDate.of(2999, 12, 20))
            .genres(List.of(Genre.INDIE, Genre.ROCK))
            .build();
    ReflectionTestUtils.setField(concert, "id", CONCERT_ID);
    ReflectionTestUtils.setField(concert, "version", 3L);
    ReflectionTestUtils.setField(concert, "updatedAt", LocalDateTime.of(2026, 11, 11, 14, 2));
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    return concert;
  }

  private RecruitPost givenPost(Concert concert, LocalDate deadline) {
    RecruitPost post =
        RecruitPost.builder()
            .concert(concert)
            .authorUserId(1L)
            .wantedCareerLevel(WantedCareerLevel.Y1_TO_3)
            .teamTypes(List.of(TeamType.FIRST_PERFORMANCE))
            .deadline(deadline)
            .description("함께할 팀을 찾습니다.")
            .build();
    ReflectionTestUtils.setField(post, "id", 5L);
    given(recruitPostRepository.findByConcertIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(post));
    return post;
  }

  private void givenParticipating(Long... bandIds) {
    given(tempPermissionChecker.findParticipantBandIds(CONCERT_ID, USER_ID))
        .willReturn(Set.of(bandIds));
  }

  private void givenJoinedGuestTeams(long count) {
    given(
            concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
                CONCERT_ID, ConcertTeamStatus.JOINED, HOST_BAND_ID))
        .willReturn(count);
  }

  // 공고 없는 공연. 서비스는 공고가 없어도 합류 팀 수를 읽는다
  private void givenNoPost() {
    given(recruitPostRepository.findByConcertIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());
    givenJoinedGuestTeams(0);
  }

  @Test
  @DisplayName("공연 정보를 그대로 담고 장르는 선언 순서, 미정 값은 null이다")
  void mapsConcertFields() {
    givenConcert();
    givenParticipating(3L);
    givenNoPost();

    ConcertDetailResponse response = service.getDetail(CONCERT_ID, USER_ID);

    assertThat(response.concertId()).isEqualTo(CONCERT_ID);
    assertThat(response.title()).isEqualTo("겨울 합동공연");
    assertThat(response.genres()).containsExactly(Genre.ROCK, Genre.INDIE);
    assertThat(response.recruitTeamCount()).isEqualTo(3);
    assertThat(response.performDate()).isEqualTo(LocalDate.of(2999, 12, 20));
    assertThat(response.startTime()).isNull();
    assertThat(response.place()).isNull();
    assertThat(response.status()).isEqualTo(ConcertStatus.PREPARING);
    assertThat(response.hostBandId()).isEqualTo(HOST_BAND_ID);
    assertThat(response.version()).isEqualTo(3L);
    assertThat(response.updatedAt()).isEqualTo(LocalDateTime.of(2026, 11, 11, 14, 2));
  }

  @Test
  @DisplayName("myBandIds는 오름차순이고 myPermissions는 둘 다 false다")
  void myBandIdsSortedAndPermissionsFixed() {
    givenConcert();
    givenParticipating(4L, 3L);
    givenNoPost();

    ConcertDetailResponse response = service.getDetail(CONCERT_ID, USER_ID);

    assertThat(response.myBandIds()).containsExactly(3L, 4L);
    assertThat(response.myPermissions().isHostLeader()).isFalse();
    assertThat(response.myPermissions().isTeamLeader()).isFalse();
  }

  @Test
  @DisplayName("공고가 없거나 삭제됐으면 recruitment는 null이다")
  void noRecruitPost() {
    givenConcert();
    givenParticipating(3L);
    givenNoPost();

    assertThat(service.getDetail(CONCERT_ID, USER_ID).recruitment()).isNull();
  }

  @Test
  @DisplayName("마감일이 오늘인 공고는 아직 RECRUITING이고 합류 팀 수(주최 제외)와 모집 팀 수, 고정 문의 수 0을 담는다")
  void recruitingPost() {
    Concert concert = givenConcert();
    givenParticipating(3L);
    givenPost(concert, TODAY);
    givenJoinedGuestTeams(1);

    ConcertDetailResponse.Recruitment recruitment =
        service.getDetail(CONCERT_ID, USER_ID).recruitment();

    assertThat(recruitment.recruitPostId()).isEqualTo(5L);
    assertThat(recruitment.status()).isEqualTo(RecruitPostStatus.RECRUITING);
    assertThat(recruitment.deadline()).isEqualTo(TODAY);
    assertThat(recruitment.joinedTeamCount()).isEqualTo(1);
    assertThat(recruitment.recruitTeamCount()).isEqualTo(3);
    assertThat(recruitment.newInquiryCount()).isZero();
  }

  @Test
  @DisplayName("마감일이 어제인 공고는 CLOSED이고 recruitment는 그대로 있다")
  void closedPost() {
    Concert concert = givenConcert();
    givenParticipating(3L);
    givenPost(concert, TODAY.minusDays(1));
    givenJoinedGuestTeams(0);

    assertThat(service.getDetail(CONCERT_ID, USER_ID).recruitment().status())
        .isEqualTo(RecruitPostStatus.CLOSED);
  }

  @Test
  @DisplayName("공연이 없으면 권한 검사 전에 CONCERT_001이다")
  void missingConcertIsNotFound() {
    given(concertRepository.findWithoutLockByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.getDetail(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(tempPermissionChecker, recruitPostRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 AUTH_005이고 공고·팀 수는 읽지 않는다")
  void nonParticipantRejected() {
    givenConcert();
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(tempPermissionChecker)
        .findParticipantBandIds(CONCERT_ID, USER_ID);

    assertThatThrownBy(() -> service.getDetail(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(recruitPostRepository, concertTeamRepository);
  }
}
