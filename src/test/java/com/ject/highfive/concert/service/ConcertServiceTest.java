package com.ject.highfive.concert.service;

import static com.ject.highfive.support.TestClock.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.concert.dto.ConcertCreateRequest;
import com.ject.highfive.concert.dto.ConcertCreateResponse;
import com.ject.highfive.concert.dto.ConcertUpdateRequest;
import com.ject.highfive.concert.dto.LineupReorderRequest;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertStatus;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.ConcertTeamStatus;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.global.exception.CommonErrorCode;
import com.ject.highfive.moderation.exception.ModerationErrorCode;
import com.ject.highfive.moderation.service.BannedWordChecker;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostStatus;
import com.ject.highfive.recruit.entity.TeamType;
import com.ject.highfive.recruit.entity.WantedCareerLevel;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.ConcertFixture;
import com.ject.highfive.support.TestClock;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ConcertServiceTest {

  private static final Long USER_ID = 10L;
  private static final Long BAND_ID = 3L;
  private static final LocalDate FUTURE = LocalDate.of(2999, 12, 20);
  private static final LocalDate PAST = LocalDate.of(2000, 1, 1);
  private static final LocalTime START = LocalTime.of(19, 0);
  private static final LocalTime END = LocalTime.of(21, 0);
  private static final Long CONCERT_ID = 12L;
  private static final Long VERSION = 3L;
  private static final LocalDate DEADLINE = LocalDate.of(2999, 12, 10);

  @Mock ConcertRepository concertRepository;
  @Mock ConcertTeamRepository concertTeamRepository;
  @Mock RecruitPostRepository recruitPostRepository;
  @Mock BandRepository bandRepository;
  @Mock ConcertPermissionChecker concertPermissionChecker;
  @Mock ApplicationEventPublisher eventPublisher;
  @Mock BannedWordChecker bannedWordChecker;
  @Spy Clock clock = TestClock.fixed();
  @InjectMocks ConcertService service;

  private ConcertCreateRequest request(LocalDate performDate, LocalTime start, LocalTime end) {
    return new ConcertCreateRequest(
        BAND_ID,
        "겨울 합동공연",
        List.of(Genre.ROCK, Genre.INDIE),
        null,
        3,
        performDate,
        start,
        end,
        "홍대 롤링홀",
        "서울 마포구 어울마당로 35",
        "SEOUL",
        null,
        null,
        500000,
        "https://cdn.example.com/posters/1.jpg");
  }

  private void givenSaveAssignsId(Long id) {
    given(concertRepository.save(any(Concert.class)))
        .willAnswer(
            invocation -> {
              Concert concert = invocation.getArgument(0);
              ReflectionTestUtils.setField(concert, "id", id);
              return concert;
            });
  }

  private void assertError(Runnable call, ConcertErrorCode expected) {
    assertThatThrownBy(call::run)
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(expected);
  }

  private Concert existingConcert(LocalDate performDate) {
    Concert concert =
        Concert.builder()
            .hostBandId(BAND_ID)
            .createdBy(1L)
            .title("겨울 합동공연")
            .recruitTeamCount(3)
            .performDate(performDate)
            .genres(List.of(Genre.ROCK))
            .build();
    ReflectionTestUtils.setField(concert, "id", CONCERT_ID);
    ReflectionTestUtils.setField(concert, "version", VERSION);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    return concert;
  }

  private ConcertUpdateRequest updateRequest(
      LocalDate performDate, LocalTime start, LocalTime end, int recruitTeamCount, Long version) {
    return new ConcertUpdateRequest(
        "봄 합동공연",
        List.of(Genre.JAZZ),
        null,
        recruitTeamCount,
        performDate,
        start,
        end,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        version);
  }

  private ConcertUpdateRequest updateRequest(
      LocalDate performDate, LocalTime start, LocalTime end, int recruitTeamCount) {
    return updateRequest(performDate, start, end, recruitTeamCount, VERSION);
  }

  private ConcertUpdateRequest updateRequest(LocalDate performDate) {
    return updateRequest(performDate, START, END, 3);
  }

  private void givenNotParticipant() {
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkParticipant(CONCERT_ID, USER_ID);
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 AUTH_005이고 공연은 그대로다")
  void nonParticipantRejected() {
    Concert concert = existingConcert(FUTURE);
    givenNotParticipant();

    assertThatThrownBy(() -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    assertThat(concert.getTitle()).isEqualTo("겨울 합동공연");
  }

  @Test
  @DisplayName("참여 팀 멤버면 수정하고 이 공연·사용자로 검사한다")
  void participantUpdates() {
    Concert concert = existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE));

    verify(concertPermissionChecker).checkParticipant(CONCERT_ID, USER_ID);
    assertThat(concert.getTitle()).isEqualTo("봄 합동공연");
  }

  @Test
  @DisplayName("공연이 없으면 권한 검사 전에 CONCERT_001이다")
  void missingConcertIsNotFoundBeforePermission() {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID)).willReturn(Optional.empty());

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE)),
        ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("멤버가 아니면 버전이 달라도 CONCERT_012가 아니라 AUTH_005다")
  void permissionCheckedBeforeVersion() {
    existingConcert(FUTURE);
    givenNotParticipant();

    assertThatThrownBy(
            () -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE, START, END, 3, 0L)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("다른 멤버가 먼저 수정해 버전이 다르면 CONCERT_012이고 공연은 그대로다")
  void staleVersionRejected() {
    Concert concert = existingConcert(FUTURE);
    ConcertUpdateRequest stale = updateRequest(FUTURE, START, END, 3, VERSION - 1);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, stale),
        ConcertErrorCode.CONCERT_MODIFIED_BY_OTHER);
    assertThat(concert.getTitle()).isEqualTo("겨울 합동공연");
    verifyNoInteractions(concertTeamRepository, recruitPostRepository);
  }

  @Test
  @DisplayName("버전이 다르면 날짜 검사보다 먼저 CONCERT_012")
  void versionCheckedBeforePerformDate() {
    existingConcert(FUTURE);
    ConcertUpdateRequest staleAndPast = updateRequest(PAST, START, END, 3, VERSION - 1);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, staleAndPast),
        ConcertErrorCode.CONCERT_MODIFIED_BY_OTHER);
  }

  private RecruitPost givenRecruitPost(Concert concert, LocalDate deadline) {
    RecruitPost post =
        RecruitPost.builder()
            .concert(concert)
            .authorUserId(USER_ID)
            .wantedCareerLevel(WantedCareerLevel.Y1_TO_3)
            .teamTypes(List.of(TeamType.ANYONE))
            .deadline(deadline)
            .description("함께할 팀을 찾습니다.")
            .build();
    given(recruitPostRepository.findForUpdateByConcertIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(post));
    return post;
  }

  private void givenJoinedGuestTeams(long count) {
    given(
            concertTeamRepository.countByConcertIdAndStatusAndBandIdNot(
                CONCERT_ID, ConcertTeamStatus.JOINED, BAND_ID))
        .willReturn(count);
  }

  @Test
  @DisplayName("요청한 밴드의 대표자가 아니면 AUTH_005이고 저장하지 않는다")
  void nonLeaderCannotCreate() {
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkLeader(USER_ID, BAND_ID);

    assertThatThrownBy(() -> service.create(USER_ID, request(FUTURE, START, END)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(concertRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("공연 날짜 오류(400)는 대표자 확인(403)보다 먼저 나온다")
  void validationBeforePermission() {
    assertError(
        () -> service.create(USER_ID, request(PAST, START, END)),
        ConcertErrorCode.PERFORM_DATE_BEFORE_TODAY);
    verifyNoInteractions(concertPermissionChecker);
  }

  @Test
  @DisplayName("공연과 주최 밴드(1번 순서, 합류 상태)를 함께 저장하고 공연 ID를 돌려준다")
  void createSavesConcertAndHostTeam() {
    givenSaveAssignsId(12L);

    ConcertCreateResponse response = service.create(USER_ID, request(FUTURE, START, END));

    assertThat(response.concertId()).isEqualTo(12L);
    verify(concertPermissionChecker).checkLeader(USER_ID, BAND_ID);

    ArgumentCaptor<Concert> concertCaptor = ArgumentCaptor.forClass(Concert.class);
    verify(concertRepository).save(concertCaptor.capture());
    Concert concert = concertCaptor.getValue();
    assertThat(concert.getHostBandId()).isEqualTo(BAND_ID);
    assertThat(concert.getCreatedBy()).isEqualTo(USER_ID);
    assertThat(concert.getUpdatedBy()).isEqualTo(USER_ID);
    assertThat(concert.getStatus()).isEqualTo(ConcertStatus.PREPARING);
    assertThat(concert.getTitle()).isEqualTo("겨울 합동공연");
    assertThat(concert.getGenres()).containsExactly(Genre.ROCK, Genre.INDIE);
    assertThat(concert.getRecruitTeamCount()).isEqualTo(3);
    assertThat(concert.getPerformDate()).isEqualTo(FUTURE);
    assertThat(concert.getStartTime()).isEqualTo(START);
    assertThat(concert.getEndTime()).isEqualTo(END);
    assertThat(concert.getPlace()).isEqualTo("홍대 롤링홀");
    assertThat(concert.getAddress()).isEqualTo("서울 마포구 어울마당로 35");
    assertThat(concert.getRegion()).isEqualTo("SEOUL");
    assertThat(concert.getRentalFee()).isEqualTo(500000);
    assertThat(concert.getPosterImageUrl()).isEqualTo("https://cdn.example.com/posters/1.jpg");

    ArgumentCaptor<ConcertTeam> teamCaptor = ArgumentCaptor.forClass(ConcertTeam.class);
    verify(concertTeamRepository).save(teamCaptor.capture());
    ConcertTeam hostTeam = teamCaptor.getValue();
    assertThat(hostTeam.getConcert()).isSameAs(concert);
    assertThat(hostTeam.getBandId()).isEqualTo(BAND_ID);
    assertThat(hostTeam.getLineupOrder()).isEqualTo(1);
    assertThat(hostTeam.getStatus()).isEqualTo(ConcertTeamStatus.JOINED);
  }

  @Test
  @DisplayName("공연 제목에 금지어가 있으면 MODERATION_001로 막고 저장하지 않는다")
  void createBannedWordRejected() {
    willThrow(new BusinessException(ModerationErrorCode.BANNED_WORD))
        .given(bannedWordChecker)
        .check("겨울 합동공연");

    assertThatThrownBy(() -> service.create(USER_ID, request(FUTURE, START, END)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ModerationErrorCode.BANNED_WORD);
    verifyNoInteractions(concertRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("수정 제목에 금지어가 있으면 MODERATION_001로 막고 공연을 바꾸지 않는다")
  void updateBannedWordRejected() {
    Concert concert = existingConcert(FUTURE);
    willThrow(new BusinessException(ModerationErrorCode.BANNED_WORD))
        .given(bannedWordChecker)
        .check("봄 합동공연");

    assertThatThrownBy(() -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ModerationErrorCode.BANNED_WORD);
    assertThat(concert.getTitle()).isEqualTo("겨울 합동공연");
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("중복된 장르는 하나로 합쳐 저장한다")
  void duplicateGenresCollapse() {
    givenSaveAssignsId(12L);
    ConcertCreateRequest request =
        new ConcertCreateRequest(
            BAND_ID,
            "겨울 합동공연",
            List.of(Genre.ROCK, Genre.INDIE, Genre.ROCK),
            null,
            3,
            FUTURE,
            START,
            END,
            null,
            null,
            null,
            null,
            null,
            null,
            null);

    service.create(USER_ID, request);

    ArgumentCaptor<Concert> concertCaptor = ArgumentCaptor.forClass(Concert.class);
    verify(concertRepository).save(concertCaptor.capture());
    assertThat(concertCaptor.getValue().getGenres()).containsExactly(Genre.ROCK, Genre.INDIE);
  }

  @Test
  @DisplayName("선택 값이 모두 미정(null)이어도 만들 수 있다")
  void undecidedOptionalValuesAllowed() {
    givenSaveAssignsId(12L);
    ConcertCreateRequest request =
        new ConcertCreateRequest(
            BAND_ID,
            "겨울 합동공연",
            List.of(Genre.ROCK),
            null,
            3,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);

    assertThat(service.create(USER_ID, request).concertId()).isEqualTo(12L);
  }

  @Test
  @DisplayName("생성에서 ETC와 직접 입력 값을 보내면 앞뒤 공백을 뺀 값으로 저장한다")
  void createStoresGenreCustomName() {
    givenSaveAssignsId(12L);
    ConcertCreateRequest request =
        new ConcertCreateRequest(
            BAND_ID,
            "겨울 합동공연",
            List.of(Genre.ROCK, Genre.ETC),
            " 시티팝 ",
            3,
            FUTURE,
            START,
            END,
            null,
            null,
            null,
            null,
            null,
            null,
            null);

    service.create(USER_ID, request);

    ArgumentCaptor<Concert> concertCaptor = ArgumentCaptor.forClass(Concert.class);
    verify(concertRepository).save(concertCaptor.capture());
    assertThat(concertCaptor.getValue().getGenreCustomName()).isEqualTo("시티팝");
  }

  @Test
  @DisplayName("시작 시간만 있으면 CONCERT_010이고 저장하지 않는다")
  void onlyStartTimeRejected() {
    assertError(
        () -> service.create(USER_ID, request(FUTURE, START, null)),
        ConcertErrorCode.PERFORM_TIME_INCOMPLETE);
    verifyNoInteractions(concertRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("종료 시간만 있으면 CONCERT_010이고 저장하지 않는다")
  void onlyEndTimeRejected() {
    assertError(
        () -> service.create(USER_ID, request(FUTURE, null, END)),
        ConcertErrorCode.PERFORM_TIME_INCOMPLETE);
    verifyNoInteractions(concertRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("종료 시간이 시작 시간보다 이르면(자정을 넘기는 공연) 그대로 받는다")
  void endBeforeStartAllowed() {
    givenSaveAssignsId(12L);

    assertThat(
            service
                .create(USER_ID, request(FUTURE, LocalTime.of(23, 0), LocalTime.of(1, 0)))
                .concertId())
        .isEqualTo(12L);
  }

  @Test
  @DisplayName("공연 날짜가 오늘 이전이면 CONCERT_002이고 저장하지 않는다")
  void pastPerformDateRejected() {
    assertError(
        () -> service.create(USER_ID, request(PAST, START, END)),
        ConcertErrorCode.PERFORM_DATE_BEFORE_TODAY);
    verifyNoInteractions(concertRepository, concertTeamRepository);
  }

  @Test
  @DisplayName("공연 날짜가 오늘이면 만들 수 있다")
  void performDateTodayAllowed() {
    givenSaveAssignsId(12L);

    assertThat(service.create(USER_ID, request(TODAY, START, END)).concertId()).isEqualTo(12L);
  }

  @Test
  @DisplayName("시간 짝과 날짜가 둘 다 틀리면 시간 짝(CONCERT_010)을 먼저 알려 준다")
  void timePairCheckedBeforeDate() {
    assertError(
        () -> service.create(USER_ID, request(PAST, START, null)),
        ConcertErrorCode.PERFORM_TIME_INCOMPLETE);
  }

  @Test
  @DisplayName("수정에 성공하면 요청 값으로 공연을 바꾸고 수정자를 기록한다")
  void updateChangesConcert() {
    Concert concert = existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, updateRequest(LocalDate.of(2999, 11, 1), START, END, 5));

    assertThat(concert.getTitle()).isEqualTo("봄 합동공연");
    assertThat(concert.getGenres()).containsExactly(Genre.JAZZ);
    assertThat(concert.getRecruitTeamCount()).isEqualTo(5);
    assertThat(concert.getPerformDate()).isEqualTo(LocalDate.of(2999, 11, 1));
    assertThat(concert.getUpdatedBy()).isEqualTo(USER_ID);
    assertThat(concert.getCreatedBy()).isEqualTo(1L);
  }

  // 날짜·시간은 그대로 두고 장소·대관비·제목만 바꿔 보는 요청 (existingConcert는 시간·장소·대관비 없음)
  private ConcertUpdateRequest placeFeeRequest(String title, String place, Integer rentalFee) {
    return new ConcertUpdateRequest(
        title,
        List.of(Genre.ROCK),
        null,
        3,
        FUTURE,
        null,
        null,
        place,
        null,
        null,
        null,
        null,
        rentalFee,
        null,
        VERSION);
  }

  @Test
  @DisplayName("공연 날짜를 바꾸면 신청자 안내가 필요한 공연 정보 변경 이벤트를 낸다")
  void updateDatePublishesInfoUpdated() {
    existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, updateRequest(LocalDate.of(2999, 11, 1), START, END, 5));

    verify(eventPublisher).publishEvent(new ConcertInfoUpdatedEvent(CONCERT_ID, USER_ID, true));
  }

  @Test
  @DisplayName("장소만 바꿔도 신청자 안내가 필요한 공연 정보 변경 이벤트를 낸다")
  void updatePlacePublishesInfoUpdated() {
    existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, placeFeeRequest("겨울 합동공연", "홍대 롤링홀", null));

    verify(eventPublisher).publishEvent(new ConcertInfoUpdatedEvent(CONCERT_ID, USER_ID, true));
  }

  @Test
  @DisplayName("대관비만 바꾸면 공연 정보 변경 이벤트를 내고, 신청자 안내는 필요 없다고 표시한다")
  void updateRentalFeePublishesInfoUpdatedWithoutReminder() {
    existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, placeFeeRequest("겨울 합동공연", null, 500000));

    verify(eventPublisher).publishEvent(new ConcertInfoUpdatedEvent(CONCERT_ID, USER_ID, false));
  }

  @Test
  @DisplayName("날짜·시간·장소·대관비가 그대로면 제목을 바꿔도 이벤트를 내지 않는다")
  void updateTitleOnlyPublishesNothing() {
    Concert concert = existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, placeFeeRequest("봄 합동공연", null, null));

    assertThat(concert.getTitle()).isEqualTo("봄 합동공연");
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("수정에서 ETC와 직접 입력 값을 보내면 앞뒤 공백을 뺀 값으로 바뀐다")
  void updateChangesGenreCustomName() {
    Concert concert = existingConcert(FUTURE);
    ConcertUpdateRequest request =
        new ConcertUpdateRequest(
            "봄 합동공연",
            List.of(Genre.ROCK, Genre.ETC),
            " 시티팝 ",
            3,
            FUTURE,
            START,
            END,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            VERSION);

    service.update(CONCERT_ID, USER_ID, request);

    assertThat(concert.getGenres()).containsExactly(Genre.ROCK, Genre.ETC);
    assertThat(concert.getGenreCustomName()).isEqualTo("시티팝");
  }

  @Test
  @DisplayName("공연이 없거나 삭제됐으면 CONCERT_001이고 다른 조회를 하지 않는다")
  void updateMissingConcertRejected() {
    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE)),
        ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertTeamRepository, recruitPostRepository);
  }

  @Test
  @DisplayName("시작 시간만 있으면 공연을 찾기 전에 CONCERT_010")
  void updateTimePairCheckedFirst() {
    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE, START, null, 3)),
        ConcertErrorCode.PERFORM_TIME_INCOMPLETE);
    verifyNoInteractions(concertRepository, concertTeamRepository, recruitPostRepository);
  }

  @Test
  @DisplayName("끝난 공연은 날짜를 그대로 두어도 수정할 수 없다 (CONCERT_017)")
  void updateEndedConcertRejected() {
    Concert concert = existingConcert(PAST);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(PAST)),
        ConcertErrorCode.CONCERT_ENDED);
    assertThat(concert.getTitle()).isEqualTo("겨울 합동공연");
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("공연 당일이면 날짜를 그대로 두고 수정할 수 있다")
  void updateOnPerformDateAllowed() {
    Concert concert = existingConcert(TODAY);

    service.update(CONCERT_ID, USER_ID, updateRequest(TODAY));

    assertThat(concert.getTitle()).isEqualTo("봄 합동공연");
  }

  @Test
  @DisplayName("끝난 공연이어도 참여 팀 멤버가 아니면 CONCERT_017이 아니라 403이다")
  void updateEndedByNonParticipantIsForbidden() {
    existingConcert(PAST);
    givenNotParticipant();

    assertThatThrownBy(() -> service.update(CONCERT_ID, USER_ID, updateRequest(PAST)))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
  }

  @Test
  @DisplayName("날짜를 과거로 바꾸면 CONCERT_002이고 공연은 그대로다")
  void changedToPastRejected() {
    Concert concert = existingConcert(FUTURE);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(PAST)),
        ConcertErrorCode.PERFORM_DATE_BEFORE_TODAY);
    assertThat(concert.getTitle()).isEqualTo("겨울 합동공연");
    assertThat(concert.getPerformDate()).isEqualTo(FUTURE);
  }

  @Test
  @DisplayName("미정이던 날짜를 과거로 정해도 바꾼 것이라 CONCERT_002")
  void undecidedToPastRejected() {
    existingConcert(null);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(PAST)),
        ConcertErrorCode.PERFORM_DATE_BEFORE_TODAY);
  }

  @Test
  @DisplayName("날짜를 미정으로 바꾸면 공고 마감일을 보지 않고 통과한다")
  void changeToUndecidedSkipsDeadlineCheck() {
    Concert concert = existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, updateRequest(null, null, null, 3));

    assertThat(concert.getPerformDate()).isNull();
    verifyNoInteractions(recruitPostRepository);
  }

  @Test
  @DisplayName("공연 날짜를 진행 중인 공고 마감일보다 앞으로 바꾸면 CONCERT_011")
  void performDateBeforeDeadlineRejected() {
    Concert concert = existingConcert(FUTURE);
    givenRecruitPost(concert, DEADLINE);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(DEADLINE.minusDays(1))),
        ConcertErrorCode.PERFORM_DATE_BEFORE_RECRUIT_DEADLINE);
  }

  @Test
  @DisplayName("공연 날짜가 공고 마감일과 같은 날이면 통과한다")
  void performDateOnDeadlineAllowed() {
    Concert concert = existingConcert(FUTURE);
    givenRecruitPost(concert, DEADLINE);

    service.update(CONCERT_ID, USER_ID, updateRequest(DEADLINE));

    assertThat(concert.getPerformDate()).isEqualTo(DEADLINE);
  }

  @Test
  @DisplayName("공고가 이미 마감됐으면 마감일보다 앞으로 옮겨도 통과한다")
  void closedRecruitPostSkipped() {
    Concert concert = existingConcert(FUTURE);
    RecruitPost post = givenRecruitPost(concert, DEADLINE);
    ReflectionTestUtils.setField(post, "status", RecruitPostStatus.CLOSED);

    service.update(CONCERT_ID, USER_ID, updateRequest(DEADLINE.minusDays(1)));

    assertThat(concert.getPerformDate()).isEqualTo(DEADLINE.minusDays(1));
  }

  @Test
  @DisplayName("공고가 없으면(삭제한 공고 포함) 마감일을 보지 않고 통과한다")
  void noRecruitPostSkipped() {
    Concert concert = existingConcert(FUTURE);

    service.update(CONCERT_ID, USER_ID, updateRequest(DEADLINE.minusDays(1)));

    verify(recruitPostRepository).findForUpdateByConcertIdAndDeletedAtIsNull(CONCERT_ID);
    assertThat(concert.getPerformDate()).isEqualTo(DEADLINE.minusDays(1));
  }

  @Test
  @DisplayName("모집 팀 수를 주최 팀을 뺀 합류 팀 수보다 적게 줄이면 CONCERT_003")
  void recruitTeamCountBelowJoinedRejected() {
    Concert concert = existingConcert(FUTURE);
    givenJoinedGuestTeams(3);

    assertError(
        () -> service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE, START, END, 2)),
        ConcertErrorCode.RECRUIT_TEAM_COUNT_BELOW_JOINED);
    assertThat(concert.getRecruitTeamCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("모집 팀 수가 합류 팀 수와 같으면 통과한다")
  void recruitTeamCountEqualToJoinedAllowed() {
    Concert concert = existingConcert(FUTURE);
    givenJoinedGuestTeams(3);

    service.update(CONCERT_ID, USER_ID, updateRequest(FUTURE, START, END, 3));

    assertThat(concert.getTitle()).isEqualTo("봄 합동공연");
  }

  // ----- 라인업 순서 변경 (JECT-233) -----

  private ConcertTeam team(Long bandId, Integer lineupOrder) {
    return ConcertTeam.builder().bandId(bandId).lineupOrder(lineupOrder).build();
  }

  private Band band(Long id) {
    Band band = BandFixture.band();
    ReflectionTestUtils.setField(band, "id", id);
    return band;
  }

  private void givenLineup(ConcertTeam... teams) {
    given(concertTeamRepository.findLineup(CONCERT_ID, ConcertTeamStatus.JOINED))
        .willReturn(List.of(teams));
  }

  // 밴드 삭제 여부는 이 목록으로 정해진다. 여기 없는 밴드는 삭제된 밴드다
  private void givenActiveBands(Long... bandIds) {
    given(bandRepository.findAllByIdInAndStatus(anyCollection(), eq(BandStatus.ACTIVE)))
        .willReturn(Arrays.stream(bandIds).map(this::band).toList());
  }

  private void reorder(Long... bandIds) {
    service.reorderLineup(CONCERT_ID, USER_ID, new LineupReorderRequest(List.of(bandIds)));
  }

  @Test
  @DisplayName("보낸 순서대로 1부터 번호를 다시 매기고, 주최 팀도 옮길 수 있다")
  void reorderRenumbersInRequestedOrder() {
    existingConcert(FUTURE);
    ConcertTeam host = team(3L, 1);
    ConcertTeam second = team(4L, 2);
    ConcertTeam third = team(5L, 3);
    givenLineup(host, second, third);
    givenActiveBands(3L, 4L, 5L);

    reorder(5L, 3L, 4L);

    assertThat(third.getLineupOrder()).isEqualTo(1);
    assertThat(host.getLineupOrder()).isEqualTo(2);
    assertThat(second.getLineupOrder()).isEqualTo(3);
    verify(concertPermissionChecker).checkParticipant(CONCERT_ID, USER_ID);
  }

  @Test
  @DisplayName("번호가 없던 팀과 구멍 난 번호가 1부터 이어지는 번호로 정리된다")
  void reorderNormalizesNullAndGaps() {
    existingConcert(FUTURE);
    ConcertTeam first = team(3L, 1);
    ConcertTeam gap = team(5L, 3);
    ConcertTeam joinedLater = team(6L, null);
    givenLineup(first, gap, joinedLater);
    givenActiveBands(3L, 5L, 6L);

    reorder(3L, 5L, 6L);

    assertThat(first.getLineupOrder()).isEqualTo(1);
    assertThat(gap.getLineupOrder()).isEqualTo(2);
    assertThat(joinedLater.getLineupOrder()).isEqualTo(3);
  }

  @Test
  @DisplayName("주최 팀뿐인 공연도 밴드 하나로 순서를 바꿀 수 있다")
  void reorderWithOnlyHostTeam() {
    existingConcert(FUTURE);
    ConcertTeam host = team(3L, null);
    givenLineup(host);
    givenActiveBands(3L);

    reorder(3L);

    assertThat(host.getLineupOrder()).isEqualTo(1);
  }

  @Test
  @DisplayName("삭제된 밴드의 팀은 비교에서 빠지고 번호도 그대로다. 앱은 보이는 밴드만 보낸다")
  void reorderIgnoresDeletedBandTeam() {
    existingConcert(FUTURE);
    ConcertTeam host = team(3L, 1);
    ConcertTeam deleted = team(4L, 2);
    ConcertTeam third = team(5L, 3);
    givenLineup(host, deleted, third);
    givenActiveBands(3L, 5L);

    reorder(5L, 3L);

    assertThat(third.getLineupOrder()).isEqualTo(1);
    assertThat(host.getLineupOrder()).isEqualTo(2);
    assertThat(deleted.getLineupOrder()).isEqualTo(2);
  }

  @Test
  @DisplayName("삭제된 밴드의 id를 보내면 CONCERT_014이고 번호는 그대로다")
  void reorderWithDeletedBandIdIsConflict() {
    existingConcert(FUTURE);
    ConcertTeam host = team(3L, 1);
    ConcertTeam deleted = team(4L, 2);
    givenLineup(host, deleted);
    givenActiveBands(3L);

    assertError(() -> reorder(4L, 3L), ConcertErrorCode.LINEUP_CHANGED);
    assertThat(host.getLineupOrder()).isEqualTo(1);
    assertThat(deleted.getLineupOrder()).isEqualTo(2);
  }

  @Test
  @DisplayName("보낸 목록에 밴드가 모자라면 CONCERT_014이고 번호는 그대로다 (그 사이 합류)")
  void reorderWithMissingBandIsConflict() {
    existingConcert(FUTURE);
    ConcertTeam host = team(3L, 1);
    ConcertTeam joined = team(4L, 2);
    givenLineup(host, joined);
    givenActiveBands(3L, 4L);

    assertError(() -> reorder(3L), ConcertErrorCode.LINEUP_CHANGED);
    assertThat(host.getLineupOrder()).isEqualTo(1);
    assertThat(joined.getLineupOrder()).isEqualTo(2);
  }

  @Test
  @DisplayName("참여 중이 아닌 밴드를 보내면 CONCERT_014이고 번호는 그대로다 (그 사이 빠짐)")
  void reorderWithUnknownBandIsConflict() {
    existingConcert(FUTURE);
    ConcertTeam host = team(3L, 1);
    givenLineup(host);
    givenActiveBands(3L);

    assertError(() -> reorder(3L, 9L), ConcertErrorCode.LINEUP_CHANGED);
    assertThat(host.getLineupOrder()).isEqualTo(1);
  }

  @Test
  @DisplayName("같은 밴드를 두 번 보내면 개수가 같아도 COMMON_004이고 팀·밴드는 읽지 않는다")
  void reorderWithDuplicateBandIsBadRequest() {
    existingConcert(FUTURE);

    assertThatThrownBy(() -> reorder(3L, 3L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(CommonErrorCode.INVALID_INPUT);
    verifyNoInteractions(concertTeamRepository, bandRepository);
  }

  @Test
  @DisplayName("공연이 없으면 권한 검사 전에 CONCERT_001이다")
  void reorderMissingConcertIsNotFoundBeforePermission() {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID)).willReturn(Optional.empty());

    assertError(() -> reorder(3L), ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker, concertTeamRepository, bandRepository);
  }

  @Test
  @DisplayName("참여 팀 멤버가 아니면 AUTH_005이고 팀·밴드는 읽지 않는다")
  void reorderNonParticipantRejected() {
    existingConcert(FUTURE);
    givenNotParticipant();

    assertThatThrownBy(() -> reorder(3L))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(concertTeamRepository, bandRepository);
  }

  private static final Long GUEST_BAND_ID = 5L;

  private ConcertTeam guestTeam(Concert concert) {
    return ConcertTeam.builder().concert(concert).bandId(GUEST_BAND_ID).build();
  }

  @Test
  @DisplayName("주최 대표자가 참여 팀을 빼면 그 팀은 KICKED가 된다")
  void removeTeamKicksTeam() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    ConcertTeam team = guestTeam(concert);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                CONCERT_ID, GUEST_BAND_ID, ConcertTeamStatus.JOINED))
        .willReturn(Optional.of(team));

    service.removeTeam(CONCERT_ID, GUEST_BAND_ID, USER_ID);

    verify(concertPermissionChecker).checkLeader(USER_ID, BAND_ID);
    assertThat(team.getStatus()).isEqualTo(ConcertTeamStatus.KICKED);
    verify(eventPublisher)
        .publishEvent(new ConcertTeamRemovedEvent(CONCERT_ID, GUEST_BAND_ID, USER_ID));
  }

  @Test
  @DisplayName("끝난 공연은 라인업 순서를 바꿀 수 없다 (CONCERT_017)")
  void reorderEndedConcertRejected() {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.endedConcert()));

    assertError(() -> reorder(BAND_ID), ConcertErrorCode.CONCERT_ENDED);
    verifyNoInteractions(concertTeamRepository);
  }

  @Test
  @DisplayName("끝난 공연은 참여 밴드를 뺄 수 없다 (CONCERT_017)")
  void removeTeamEndedConcertRejected() {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(ConcertFixture.endedConcert()));

    assertError(
        () -> service.removeTeam(CONCERT_ID, GUEST_BAND_ID, USER_ID),
        ConcertErrorCode.CONCERT_ENDED);
    verifyNoInteractions(concertTeamRepository, eventPublisher);
  }

  @Test
  @DisplayName("주최 대표자가 아니면 403이고 팀은 그대로다")
  void removeTeamRejectsNonHostLeader() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkLeader(USER_ID, BAND_ID);

    assertThatThrownBy(() -> service.removeTeam(CONCERT_ID, GUEST_BAND_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    verifyNoInteractions(concertTeamRepository);
  }

  @Test
  @DisplayName("주최 팀을 빼려 하면 409 CONCERT_008이다")
  void removeTeamRejectsHostTeam() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));

    assertThatThrownBy(() -> service.removeTeam(CONCERT_ID, BAND_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.HOST_TEAM_NOT_REMOVABLE);
    verifyNoInteractions(concertTeamRepository);
  }

  @Test
  @DisplayName("참여 중이 아닌 밴드(이미 빠졌거나 처음부터 없음)는 404 CONCERT_007이다")
  void removeTeamRejectsNotParticipating() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    given(
            concertTeamRepository.findByConcertIdAndBandIdAndStatus(
                CONCERT_ID, GUEST_BAND_ID, ConcertTeamStatus.JOINED))
        .willReturn(Optional.empty());

    assertThatThrownBy(() -> service.removeTeam(CONCERT_ID, GUEST_BAND_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.TEAM_NOT_PARTICIPATING);
  }

  @Test
  @DisplayName("없거나 삭제된 공연이면 404 CONCERT_001이고 권한 확인까지 가지 않는다")
  void removeTeamRejectsMissingConcert() {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID)).willReturn(Optional.empty());

    assertThatThrownBy(() -> service.removeTeam(CONCERT_ID, GUEST_BAND_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker, concertTeamRepository);
  }

  @Test
  @DisplayName("주최 대표자가 준비 중인 공연을 삭제하면 deletedAt이 찍힌다")
  void deleteMarksDeletedAt() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));

    service.delete(CONCERT_ID, USER_ID);

    verify(concertPermissionChecker).checkLeader(USER_ID, BAND_ID);
    assertThat(concert.getDeletedAt()).isNotNull();
    verify(eventPublisher)
        .publishEvent(new ConcertDeletedEvent(CONCERT_ID, concert.getTitle(), USER_ID));
  }

  @Test
  @DisplayName("주최 대표자가 아니면 403이고 삭제되지 않는다")
  void deleteRejectsNonHostLeader() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));
    willThrow(new BusinessException(AuthErrorCode.FORBIDDEN))
        .given(concertPermissionChecker)
        .checkLeader(USER_ID, BAND_ID);

    assertThatThrownBy(() -> service.delete(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(AuthErrorCode.FORBIDDEN);
    assertThat(concert.getDeletedAt()).isNull();
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("티켓 판매가 시작된 공연은 409 CONCERT_009이고 삭제되지 않는다")
  void deleteRejectsSellingConcert() {
    Concert concert = ConcertFixture.concert(BAND_ID);
    concert.startSelling();
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID))
        .willReturn(Optional.of(concert));

    assertThatThrownBy(() -> service.delete(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.SELLING_CONCERT_NOT_DELETABLE);
    assertThat(concert.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("없거나 이미 삭제된 공연이면 404 CONCERT_001이다")
  void deleteRejectsMissingConcert() {
    given(concertRepository.findByIdAndDeletedAtIsNull(CONCERT_ID)).willReturn(Optional.empty());

    assertThatThrownBy(() -> service.delete(CONCERT_ID, USER_ID))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(ConcertErrorCode.CONCERT_NOT_FOUND);
    verifyNoInteractions(concertPermissionChecker);
  }
}
