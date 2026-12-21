package com.ject.highfive.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.auth.apple.AppleTokenClient;
import com.ject.highfive.auth.apple.AppleTokenEncryptor;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.service.BandLeaderDelegatedEvent;
import com.ject.highfive.booking.entity.Booking;
import com.ject.highfive.booking.entity.BookingCancelState;
import com.ject.highfive.booking.repository.BookingRepository;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.concert.entity.Concert;
import com.ject.highfive.concert.entity.ConcertTeam;
import com.ject.highfive.concert.entity.Genre;
import com.ject.highfive.concert.repository.ConcertRepository;
import com.ject.highfive.concert.repository.ConcertTeamRepository;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.recruit.entity.RecruitPost;
import com.ject.highfive.recruit.entity.RecruitPostFavorite;
import com.ject.highfive.recruit.repository.RecruitPostFavoriteRepository;
import com.ject.highfive.recruit.repository.RecruitPostRepository;
import com.ject.highfive.support.ApiIntegrationTest;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.BookingFixture;
import com.ject.highfive.support.RecruitPostFixture;
import com.ject.highfive.support.TicketPageFixture;
import com.ject.highfive.ticket.entity.TicketPage;
import com.ject.highfive.ticket.repository.TicketPageRepository;
import com.ject.highfive.upload.service.UserProfileImageCleaner;
import com.ject.highfive.user.config.WithdrawalProperties;
import com.ject.highfive.user.entity.SocialProvider;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.entity.UserGenre;
import com.ject.highfive.user.entity.UserPosition;
import com.ject.highfive.user.entity.UserSocialAccount;
import com.ject.highfive.user.entity.UserStatus;
import com.ject.highfive.user.repository.UserGenreRepository;
import com.ject.highfive.user.repository.UserPositionRepository;
import com.ject.highfive.user.repository.UserRepository;
import com.ject.highfive.user.repository.UserSocialAccountRepository;
import com.ject.highfive.user.service.UserWithdrawalService;
import com.ject.highfive.user.service.UserWithdrawnEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 탈퇴 가능 여부 조회와 회원 탈퇴를 실제 DB(H2)까지 거쳐 확인한다. 외부 연동(Redis·애플·S3)은 @ApiIntegrationTest의 가짜를 쓴다
@ApiIntegrationTest
@RecordApplicationEvents
class UserWithdrawalApiTest {

  private static final AtomicInteger SEQUENCE = new AtomicInteger();
  private static final LocalDateTime JOINED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
  private static final LocalDate ENDED_DATE = LocalDate.of(2020, 1, 1);
  private static final LocalDate FUTURE_DATE = LocalDate.of(2999, 12, 20);

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;
  @Autowired UserSocialAccountRepository userSocialAccountRepository;
  @Autowired UserGenreRepository userGenreRepository;
  @Autowired UserPositionRepository userPositionRepository;
  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired ConcertRepository concertRepository;
  @Autowired ConcertTeamRepository concertTeamRepository;
  @Autowired TicketPageRepository ticketPageRepository;
  @Autowired BookingRepository bookingRepository;
  @Autowired RecruitPostRepository recruitPostRepository;
  @Autowired RecruitPostFavoriteRepository recruitPostFavoriteRepository;
  @Autowired ApplicationEvents events;
  @Autowired RefreshTokenRepository refreshTokenRepository;
  @Autowired UserProfileImageCleaner userProfileImageCleaner;
  @Autowired AppleTokenClient appleTokenClient;
  @Autowired AppleTokenEncryptor appleTokenEncryptor;
  @Autowired UserWithdrawalService userWithdrawalService;

  private interface ThrowingRunnable {
    void run() throws Exception;
  }

  // 설정값을 바꾸려고 컨텍스트를 새로 띄우지 않도록, 서비스가 쓰는 설정만 잠시 바꿨다가 되돌린다
  private void withRestrictionDisabled(ThrowingRunnable body) throws Exception {
    Object original = ReflectionTestUtils.getField(userWithdrawalService, "withdrawalProperties");
    ReflectionTestUtils.setField(
        userWithdrawalService, "withdrawalProperties", new WithdrawalProperties(true));
    try {
      body.run();
    } finally {
      ReflectionTestUtils.setField(userWithdrawalService, "withdrawalProperties", original);
    }
  }

  // 닉네임은 UNIQUE이고 테스트끼리 H2 DB를 공유하므로 이 클래스만 쓰는 접두어를 쓴다
  private User newUser() {
    User user = User.signUp();
    user.updateProfile("탈퇴" + SEQUENCE.incrementAndGet(), "https://img.example/me.png");
    return userRepository.save(user);
  }

  private Band bandWith(User leader, User... members) {
    Band band = bandRepository.save(BandFixture.band());
    bandMemberRepository.save(BandMember.leader(band, leader, JOINED_AT));
    for (User member : members) {
      bandMemberRepository.save(BandMember.member(band, member, JOINED_AT));
    }
    return band;
  }

  // performDate가 null이면 날짜 미정 공연. 주최 밴드도 참여 팀 행을 갖는다
  private Concert concertHostedBy(Band band, LocalDate performDate) {
    Concert concert =
        concertRepository.save(
            Concert.builder()
                .hostBandId(band.getId())
                .createdBy(1L)
                .title("탈퇴 공연")
                .recruitTeamCount(3)
                .performDate(performDate)
                .genres(List.of(Genre.ROCK))
                .build());
    concertTeamRepository.save(
        ConcertTeam.builder().concert(concert).bandId(band.getId()).lineupOrder(1).build());
    return concert;
  }

  // 관객 취소 흐름 그대로: 입금 대기에서 취소 → 입금 확인 필요, 입금 확인 후 취소 → 환불 필요, 처리 완료 → 취소 완료
  private TicketPage canceledBooking(Concert concert, BookingCancelState cancelState) {
    TicketPage page = ticketPageRepository.save(TicketPageFixture.ticketPage(concert.getId()));
    Booking booking =
        BookingFixture.booking(page.getId(), "010-0000-" + SEQUENCE.incrementAndGet());
    if (cancelState != BookingCancelState.PAYMENT_CHECK_NEEDED) {
      booking.confirmPayment(1L, JOINED_AT);
    }
    booking.cancel(JOINED_AT);
    if (cancelState == BookingCancelState.CANCEL_DONE) {
      booking.completeCancel(1L, JOINED_AT);
    }
    assertThat(booking.getCancelState()).isEqualTo(cancelState);
    bookingRepository.save(booking);
    return page;
  }

  private String bearer(User user) {
    return "Bearer " + jwtTokenProvider.createAccessToken(user.getId());
  }

  private ResultActions check(User user) throws Exception {
    return mockMvc.perform(
        get("/api/v1/users/me/withdrawal-check").header(HttpHeaders.AUTHORIZATION, bearer(user)));
  }

  private ResultActions withdraw(User user) throws Exception {
    return mockMvc.perform(
        delete("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, bearer(user)));
  }

  private BandMemberStatus membershipOf(Band band, User user) {
    return bandMemberRepository
        .findByBandIdAndUserId(band.getId(), user.getId())
        .orElseThrow()
        .getStatus();
  }

  @Test
  @DisplayName("팀원으로만 속한 회원은 바로 탈퇴하고, 소속 행·찜·프로필 사진 파일·소셜 연결·토큰이 지워지며 밴드는 남는다")
  void memberWithdraws() throws Exception {
    final User leader = newUser();
    User member = newUser();
    String providerUserId = UUID.randomUUID().toString();
    userSocialAccountRepository.save(
        UserSocialAccount.builder()
            .user(member)
            .provider(SocialProvider.KAKAO)
            .providerUserId(providerUserId)
            .build());
    userGenreRepository.save(new UserGenre(member, GenreCode.ROCK, null));
    userPositionRepository.save(new UserPosition(member, PositionCode.VOCAL, null));
    Band band = bandWith(leader, member);
    // 이전에 나갔던(LEFT) 소속 행도 탈퇴 시 함께 삭제된다
    Band pastBand = bandWith(leader);
    BandMember pastMembership =
        bandMemberRepository.save(BandMember.member(pastBand, member, JOINED_AT));
    pastMembership.removeFromBand(JOINED_AT.plusDays(1));
    bandMemberRepository.save(pastMembership);
    // 모집 공고 찜은 탈퇴한 회원의 것만 삭제되고 다른 회원의 찜은 남는다
    RecruitPost post =
        recruitPostRepository.save(
            RecruitPostFixture.recruitPost(concertHostedBy(band, FUTURE_DATE)));
    recruitPostFavoriteRepository.save(
        RecruitPostFavorite.builder().userId(member.getId()).recruitPost(post).build());
    recruitPostFavoriteRepository.save(
        RecruitPostFavorite.builder().userId(leader.getId()).recruitPost(post).build());

    check(member)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.withdrawable").value(true))
        .andExpect(jsonPath("$.data.blockers").isEmpty())
        .andExpect(jsonPath("$.data.bandsToDelete").isEmpty());

    withdraw(member).andExpect(status().isOk()).andExpect(jsonPath("$.data").isMap());

    User withdrawn = userRepository.findById(member.getId()).orElseThrow();
    assertThat(withdrawn.getStatus()).isEqualTo(UserStatus.WITHDRAWN);
    assertThat(withdrawn.getNickname()).isNull();
    assertThat(withdrawn.getProfileImageUrl()).isNull();
    assertThat(withdrawn.getWithdrawnAt()).isNotNull();
    assertThat(bandMemberRepository.findByBandIdAndUserId(band.getId(), member.getId())).isEmpty();
    assertThat(bandMemberRepository.findByBandIdAndUserId(pastBand.getId(), member.getId()))
        .isEmpty();
    assertThat(membershipOf(band, leader)).isEqualTo(BandMemberStatus.ACTIVE);
    assertThat(bandRepository.findById(band.getId()).orElseThrow().getStatus())
        .isEqualTo(BandStatus.ACTIVE);
    assertThat(
            userSocialAccountRepository.findByProviderAndProviderUserId(
                SocialProvider.KAKAO, providerUserId))
        .isEmpty();
    assertThat(userGenreRepository.findAllByUserIdOrderByIdAsc(member.getId())).isEmpty();
    assertThat(userPositionRepository.findAllByUserIdOrderByIdAsc(member.getId())).isEmpty();
    assertThat(
            recruitPostFavoriteRepository.findRecruitPostIdsByUserId(
                member.getId(), List.of(post.getId())))
        .isEmpty();
    assertThat(
            recruitPostFavoriteRepository.findRecruitPostIdsByUserId(
                leader.getId(), List.of(post.getId())))
        .containsExactly(post.getId());
    verify(refreshTokenRepository).deleteByUserId(member.getId());
    verify(userProfileImageCleaner).deleteAllOf(member.getId());
    verify(appleTokenClient, never()).revokeRefreshToken(any(), any());
    assertThat(events.stream(UserWithdrawnEvent.class))
        .anySatisfy(
            event -> {
              assertThat(event.userId()).isEqualTo(member.getId());
              assertThat(event.leftBandIds()).containsExactly(band.getId());
              assertThat(event.deletedBandIds()).isEmpty();
            });
  }

  @Test
  @DisplayName("다른 팀원이 있는 밴드의 대표자는 조회에 LEADER_HAS_MEMBERS와 팀원 수가 나오고 탈퇴는 USER_006으로 막힌다")
  void leaderWithMembersBlocked() throws Exception {
    User leader = newUser();
    Band band = bandWith(leader, newUser(), newUser());

    check(leader)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.withdrawable").value(false))
        .andExpect(jsonPath("$.data.blockers[0].type").value("LEADER_HAS_MEMBERS"))
        .andExpect(jsonPath("$.data.blockers[0].bandId").value(band.getId()))
        .andExpect(jsonPath("$.data.blockers[0].bandName").value(band.getName()))
        .andExpect(jsonPath("$.data.blockers[0].memberCount").value(3))
        .andExpect(jsonPath("$.data.blockers[0].concertId").doesNotExist())
        .andExpect(jsonPath("$.data.bandsToDelete").isEmpty());

    withdraw(leader)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_006"));

    assertThat(userRepository.findById(leader.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.ACTIVE);
    assertThat(membershipOf(band, leader)).isEqualTo(BandMemberStatus.ACTIVE);
    verify(refreshTokenRepository, never()).deleteByUserId(leader.getId());
    verify(userProfileImageCleaner, never()).deleteAllOf(leader.getId());
  }

  @Test
  @DisplayName("혼자인 밴드가 끝나지 않은 공연(날짜 미정 포함)에 참여 중이면 CONCERT_NOT_ENDED로 막힌다")
  void soloBandWithOngoingConcertBlocked() throws Exception {
    User leader = newUser();
    Band band = bandWith(leader);
    Concert future = concertHostedBy(band, FUTURE_DATE);
    Concert undecided = concertHostedBy(band, null);
    concertHostedBy(band, ENDED_DATE);

    check(leader)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.withdrawable").value(false))
        .andExpect(jsonPath("$.data.blockers.length()").value(2))
        .andExpect(jsonPath("$.data.blockers[0].type").value("CONCERT_NOT_ENDED"))
        .andExpect(jsonPath("$.data.blockers[0].memberCount").value(1))
        .andExpect(jsonPath("$.data.blockers[0].concertId").value(future.getId()))
        .andExpect(jsonPath("$.data.blockers[0].concertTitle").value("탈퇴 공연"))
        .andExpect(jsonPath("$.data.blockers[1].concertId").value(undecided.getId()))
        .andExpect(jsonPath("$.data.bandsToDelete[0].bandId").value(band.getId()));

    withdraw(leader)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_006"));
    assertThat(bandRepository.findById(band.getId()).orElseThrow().getStatus())
        .isEqualTo(BandStatus.ACTIVE);
  }

  @Test
  @DisplayName("혼자인 밴드가 게스트 팀으로 참여 중인 공연도 막고, 삭제된 공연은 보지 않는다")
  void soloBandAsGuestBlockedAndDeletedConcertIgnored() throws Exception {
    User leader = newUser();
    Band solo = bandWith(leader);
    Concert guestConcert = concertHostedBy(bandWith(newUser()), FUTURE_DATE);
    concertTeamRepository.save(
        ConcertTeam.builder().concert(guestConcert).bandId(solo.getId()).lineupOrder(2).build());
    Concert deleted = concertHostedBy(solo, FUTURE_DATE);
    ReflectionTestUtils.setField(deleted, "deletedAt", JOINED_AT);
    concertRepository.save(deleted);

    check(leader)
        .andExpect(jsonPath("$.data.blockers.length()").value(1))
        .andExpect(jsonPath("$.data.blockers[0].type").value("CONCERT_NOT_ENDED"))
        .andExpect(jsonPath("$.data.blockers[0].bandId").value(solo.getId()))
        .andExpect(jsonPath("$.data.blockers[0].concertId").value(guestConcert.getId()));
  }

  @Test
  @DisplayName("혼자인 밴드가 주최한 끝난 공연에 환불·입금 확인이 남으면 REFUND_PENDING, 처리가 끝났으면 막지 않는다")
  void soloBandWithPendingCancelBlocked() throws Exception {
    User leader = newUser();
    Band band = bandWith(leader);
    Concert refund = concertHostedBy(band, ENDED_DATE);
    canceledBooking(refund, BookingCancelState.REFUND_NEEDED);
    Concert paymentCheck = concertHostedBy(band, ENDED_DATE);
    canceledBooking(paymentCheck, BookingCancelState.PAYMENT_CHECK_NEEDED);
    Concert done = concertHostedBy(band, ENDED_DATE);
    canceledBooking(done, BookingCancelState.CANCEL_DONE);
    // 다시 만들기로 비활성화된 페이지의 신청은 처리할 화면이 없으므로 막지 않는다
    Concert recreated = concertHostedBy(band, ENDED_DATE);
    TicketPage oldPage = canceledBooking(recreated, BookingCancelState.REFUND_NEEDED);
    oldPage.deactivate(JOINED_AT);
    ticketPageRepository.save(oldPage);

    check(leader)
        .andExpect(jsonPath("$.data.withdrawable").value(false))
        .andExpect(jsonPath("$.data.blockers.length()").value(2))
        .andExpect(jsonPath("$.data.blockers[0].type").value("REFUND_PENDING"))
        .andExpect(jsonPath("$.data.blockers[0].concertId").value(refund.getId()))
        .andExpect(jsonPath("$.data.blockers[1].concertId").value(paymentCheck.getId()));

    withdraw(leader)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("USER_006"));
  }

  @Test
  @DisplayName("혼자인 밴드의 공연이 모두 끝났으면 탈퇴하고 밴드도 삭제되며, 남은 토큰으로 다시 부르면 401 AUTH_004")
  void soloLeaderWithdrawsAndBandDeleted() throws Exception {
    User leader = newUser();
    Band solo = bandWith(leader);
    concertHostedBy(solo, ENDED_DATE);
    Band other = bandWith(newUser(), leader);

    check(leader)
        .andExpect(jsonPath("$.data.withdrawable").value(true))
        .andExpect(jsonPath("$.data.bandsToDelete.length()").value(1))
        .andExpect(jsonPath("$.data.bandsToDelete[0].bandId").value(solo.getId()))
        .andExpect(jsonPath("$.data.bandsToDelete[0].bandName").value(solo.getName()));

    withdraw(leader).andExpect(status().isOk());

    Band deleted = bandRepository.findById(solo.getId()).orElseThrow();
    assertThat(deleted.getStatus()).isEqualTo(BandStatus.DELETED);
    assertThat(deleted.getDeletedAt()).isNotNull();
    assertThat(bandMemberRepository.findByBandIdAndUserId(solo.getId(), leader.getId())).isEmpty();
    assertThat(bandMemberRepository.findByBandIdAndUserId(other.getId(), leader.getId())).isEmpty();
    assertThat(bandRepository.findById(other.getId()).orElseThrow().getStatus())
        .isEqualTo(BandStatus.ACTIVE);
    assertThat(events.stream(UserWithdrawnEvent.class))
        .anySatisfy(
            event -> {
              assertThat(event.leftBandIds()).containsExactly(solo.getId(), other.getId());
              assertThat(event.deletedBandIds()).containsExactly(solo.getId());
            });

    withdraw(leader)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
    check(leader)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
  }

  @Test
  @DisplayName("탈퇴 제한을 끄면 팀원이 있는 밴드의 대표자도 탈퇴하고, 가장 먼저 합류한 팀원이 대표자가 된다")
  void restrictionDisabledHandsOverLeader() throws Exception {
    User leader = newUser();
    User earliest = newUser();
    User later = newUser();
    Band band = bandRepository.save(BandFixture.band());
    bandMemberRepository.save(BandMember.leader(band, leader, JOINED_AT));
    bandMemberRepository.save(BandMember.member(band, later, JOINED_AT.plusDays(2)));
    bandMemberRepository.save(BandMember.member(band, earliest, JOINED_AT.plusDays(1)));
    concertHostedBy(band, FUTURE_DATE);

    withRestrictionDisabled(
        () -> {
          check(leader)
              .andExpect(status().isOk())
              .andExpect(jsonPath("$.data.withdrawable").value(true))
              .andExpect(jsonPath("$.data.blockers").isEmpty())
              .andExpect(jsonPath("$.data.bandsToDelete").isEmpty());
          withdraw(leader).andExpect(status().isOk());
        });

    assertThat(userRepository.findById(leader.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.WITHDRAWN);
    assertThat(bandRepository.findById(band.getId()).orElseThrow().getStatus())
        .isEqualTo(BandStatus.ACTIVE);
    assertThat(bandMemberRepository.findByBandIdAndUserId(band.getId(), leader.getId())).isEmpty();
    assertThat(bandMemberRepository.findByBandIdAndUserId(band.getId(), earliest.getId()))
        .hasValueSatisfying(member -> assertThat(member.isActiveLeader()).isTrue());
    assertThat(bandMemberRepository.findByBandIdAndUserId(band.getId(), later.getId()))
        .hasValueSatisfying(member -> assertThat(member.isActiveLeader()).isFalse());
    assertThat(events.stream(BandLeaderDelegatedEvent.class))
        .anySatisfy(
            event -> {
              assertThat(event.bandId()).isEqualTo(band.getId());
              assertThat(event.previousLeaderUserId()).isEqualTo(leader.getId());
              assertThat(event.newLeaderUserId()).isEqualTo(earliest.getId());
            });
  }

  @Test
  @DisplayName("탈퇴 제한을 끄면 혼자인 밴드는 끝나지 않은 공연·취소 처리가 남아 있어도 탈퇴하고 밴드가 삭제된다")
  void restrictionDisabledDeletesSoloBand() throws Exception {
    User leader = newUser();
    Band band = bandWith(leader);
    concertHostedBy(band, FUTURE_DATE);
    canceledBooking(concertHostedBy(band, ENDED_DATE), BookingCancelState.REFUND_NEEDED);

    withRestrictionDisabled(
        () -> {
          check(leader)
              .andExpect(jsonPath("$.data.withdrawable").value(true))
              .andExpect(jsonPath("$.data.blockers").isEmpty())
              .andExpect(jsonPath("$.data.bandsToDelete[0].bandId").value(band.getId()));
          withdraw(leader).andExpect(status().isOk());
        });

    assertThat(bandRepository.findById(band.getId()).orElseThrow().getStatus())
        .isEqualTo(BandStatus.DELETED);
    assertThat(events.stream(BandLeaderDelegatedEvent.class)).isEmpty();
  }

  @Test
  @DisplayName("탈퇴 전에 받은 액세스 토큰은 만료 전이라도 로그인이 필요한 API에서 401 AUTH_004")
  void remainingAccessTokenRejectedAfterWithdrawal() throws Exception {
    User user = newUser();
    String token = bearer(user);
    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, token))
        .andExpect(status().isOk());

    withdraw(user).andExpect(status().isOk());

    mockMvc
        .perform(get("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, token))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("AUTH_004"));
  }

  @Test
  @DisplayName("탈퇴한 회원의 닉네임은 다른 회원이 다시 쓸 수 있다")
  void nicknameReusable() throws Exception {
    User user = newUser();
    String nickname = user.getNickname();

    withdraw(user).andExpect(status().isOk());

    assertThat(userRepository.existsByNicknameAndIdNot(nickname, -1L)).isFalse();
  }

  @Test
  @DisplayName("가입 중(PENDING)인 회원도 탈퇴할 수 있다")
  void pendingUserWithdraws() throws Exception {
    User pending = userRepository.save(User.signUp());

    check(pending).andExpect(jsonPath("$.data.withdrawable").value(true));
    withdraw(pending).andExpect(status().isOk());

    assertThat(userRepository.findById(pending.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.WITHDRAWN);
  }

  @Test
  @DisplayName("애플 회원이 탈퇴하면 커밋 뒤 암호화 refresh token을 복호화해 애플 토큰 폐기를 요청한다")
  void appleUserWithdrawsAndRevokesTokenAfterCommit() throws Exception {
    User appleUser = newUser();
    String providerUserId = UUID.randomUUID().toString();
    userSocialAccountRepository.save(
        UserSocialAccount.builder()
            .user(appleUser)
            .provider(SocialProvider.APPLE)
            .providerUserId(providerUserId)
            .appleRefreshToken("enc-apple-rt")
            .appleClientId("com.example.app")
            .build());
    given(appleTokenEncryptor.decrypt("enc-apple-rt")).willReturn(Optional.of("plain-apple-rt"));

    withdraw(appleUser).andExpect(status().isOk());

    assertThat(
            userSocialAccountRepository.findByProviderAndProviderUserId(
                SocialProvider.APPLE, providerUserId))
        .isEmpty();
    verify(appleTokenClient).revokeRefreshToken("plain-apple-rt", "com.example.app");
    assertThat(events.stream(UserWithdrawnEvent.class))
        .anySatisfy(
            event -> {
              assertThat(event.userId()).isEqualTo(appleUser.getId());
              assertThat(event.encryptedAppleRefreshToken()).isEqualTo("enc-apple-rt");
              assertThat(event.toString())
                  .doesNotContain("enc-apple-rt")
                  .contains("encryptedAppleRefreshToken=[PROTECTED]");
            });
  }

  @Test
  @DisplayName("번들 ID 없이 저장된 예전 애플 토큰도 탈퇴하면 폐기를 요청한다")
  void appleTokenWithoutClientIdIsStillRevoked() throws Exception {
    User appleUser = newUser();
    userSocialAccountRepository.save(
        UserSocialAccount.builder()
            .user(appleUser)
            .provider(SocialProvider.APPLE)
            .providerUserId(UUID.randomUUID().toString())
            .appleRefreshToken("enc-old-rt")
            .build());
    given(appleTokenEncryptor.decrypt("enc-old-rt")).willReturn(Optional.of("plain-old-rt"));

    withdraw(appleUser).andExpect(status().isOk());

    verify(appleTokenClient).revokeRefreshToken("plain-old-rt", null);
  }

  @Test
  @DisplayName("탈퇴 이벤트 발행 뒤 트랜잭션이 롤백되면 소속·찜 삭제가 원복되고 S3 삭제·애플 revoke는 실행되지 않는다")
  void rollbackAfterEventRestoresDataAndSkipsS3Cleanup() throws Exception {
    User leader = newUser();
    User member = newUser();
    String appleSub = UUID.randomUUID().toString();
    userSocialAccountRepository.save(
        UserSocialAccount.builder()
            .user(member)
            .provider(SocialProvider.APPLE)
            .providerUserId(appleSub)
            .appleRefreshToken("enc-rollback-rt")
            .build());
    Band band = bandWith(leader, member);
    RecruitPost post =
        recruitPostRepository.save(
            RecruitPostFixture.recruitPost(concertHostedBy(band, FUTURE_DATE)));
    recruitPostFavoriteRepository.save(
        RecruitPostFavorite.builder().userId(member.getId()).recruitPost(post).build());
    willThrow(new RuntimeException("redis failure"))
        .given(refreshTokenRepository)
        .deleteByUserId(member.getId());

    withdraw(member)
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("COMMON_005"));

    assertThat(userRepository.findById(member.getId()).orElseThrow().getStatus())
        .isEqualTo(UserStatus.ACTIVE);
    assertThat(membershipOf(band, member)).isEqualTo(BandMemberStatus.ACTIVE);
    assertThat(
            recruitPostFavoriteRepository.findRecruitPostIdsByUserId(
                member.getId(), List.of(post.getId())))
        .containsExactly(post.getId());
    assertThat(
            userSocialAccountRepository.findByUserIdAndProvider(
                member.getId(), SocialProvider.APPLE))
        .isPresent();
    verify(userProfileImageCleaner, never()).deleteAllOf(member.getId());
    verify(appleTokenClient, never()).revokeRefreshToken(any(), any());
  }
}
