package com.ject.highfive.band.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandMediaType;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandSnsLink;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.GenreCode;
import com.ject.highfive.code.entity.PositionCode;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.global.exception.ConstraintViolations;
import com.ject.highfive.support.BandFixture;
import com.ject.highfive.support.MySqlRepositoryTest;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

// V3·V5·V8 마이그레이션의 밴드 테이블 제약을 실제 MySQL에서 확인한다
@MySqlRepositoryTest
class BandRepositoryTest {

  @Autowired BandRepository bandRepository;
  @Autowired BandMemberRepository bandMemberRepository;
  @Autowired BandGenreRepository bandGenreRepository;
  @Autowired BandPositionRepository bandPositionRepository;
  @Autowired BandSnsLinkRepository bandSnsLinkRepository;
  @Autowired BandMediaRepository bandMediaRepository;
  @Autowired BandRegionDistrictRepository bandRegionDistrictRepository;
  @Autowired UserRepository userRepository;
  @Autowired EntityManager entityManager;

  private static Band band(String name, String inviteCode) {
    return Band.builder()
        .name(name)
        .careerLevel(CareerLevel.Y1_TO_3)
        .regionCode(RegionCode.SEOUL)
        .introduction("소개")
        .inviteCode(inviteCode)
        .createdByUserId(1L)
        .build();
  }

  @Test
  @DisplayName("V5 이후 이름이 같은 밴드도, 공백 포함 20자 이름도 저장된다")
  void sameNameAndTwentyCharsAreAllowed() {
    String twenty = "가나다라마바사아자 ABCDEFGHI1";
    bandRepository.saveAndFlush(band("새벽세시", "CCCC"));
    bandRepository.saveAndFlush(band("새벽세시", "DDDD"));
    Band saved = bandRepository.saveAndFlush(band(twenty, "KKKK"));

    assertThat(bandRepository.findById(saved.getId()).orElseThrow().getName()).isEqualTo(twenty);
  }

  @Test
  @DisplayName("V12 이후 연주 기간 컬럼은 3단계만 받는다 (5년 이상 철회)")
  void careerLevelColumnHasThreeLevels() {
    Object columnType =
        entityManager
            .createNativeQuery(
                "select column_type from information_schema.columns"
                    + " where table_schema = database() and table_name = 'bands'"
                    + " and column_name = 'career_level'")
            .getSingleResult();

    assertThat(columnType).isEqualTo("enum('OVER_3Y','UNDER_1Y','Y1_TO_3')");
    assertThat(CareerLevel.values())
        .extracting(Enum::name)
        .containsExactlyInAnyOrder("UNDER_1Y", "Y1_TO_3", "OVER_3Y");
  }

  @Test
  @DisplayName("V12 이후 3단계는 모두 저장되고, OVER_5Y는 DB가 거절한다")
  void over5YearsIsRejectedByDatabase() {
    Band band = null;
    for (CareerLevel level : CareerLevel.values()) {
      band =
          bandRepository.saveAndFlush(
              Band.builder()
                  .name("기간밴드")
                  .careerLevel(level)
                  .regionCode(RegionCode.SEOUL)
                  .introduction("소개")
                  .inviteCode("CL" + level.ordinal() + "Z")
                  .createdByUserId(1L)
                  .build());
    }
    Long bandId = band.getId();

    assertThatThrownBy(
            () ->
                entityManager
                    .createNativeQuery("update bands set career_level = 'OVER_5Y' where id = :id")
                    .setParameter("id", bandId)
                    .executeUpdate())
        .isInstanceOf(RuntimeException.class);
  }

  @Test
  @DisplayName("V5 이후 소개는 NOT NULL이라 비우면 저장되지 않는다")
  void introductionIsNotNull() {
    Band noIntroduction =
        Band.builder()
            .name("소개없음")
            .careerLevel(CareerLevel.Y1_TO_3)
            .regionCode(RegionCode.SEOUL)
            .inviteCode("LLLL")
            .createdByUserId(1L)
            .build();

    assertThatThrownBy(() -> bandRepository.saveAndFlush(noIntroduction))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("방 코드도 대소문자를 구분해 저장하고 겹치면 막는다")
  void inviteCodeIsUnique() {
    bandRepository.saveAndFlush(band("코드밴드", "EEEE"));

    assertThat(bandRepository.existsByInviteCode("EEEE")).isTrue();
    assertThat(bandRepository.existsByInviteCode("eeee")).isFalse();
    assertThatThrownBy(() -> bandRepository.saveAndFlush(band("다른밴드", "EEEE")))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("살아 있는 밴드에 ACTIVE로 속해 있으면 hasActiveBand 조회가 참이다")
  void activeMembershipQuery() {
    User user = userRepository.saveAndFlush(User.signUp());
    Band band = bandRepository.saveAndFlush(band("소속밴드", "FFFF"));
    bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));

    assertThat(
            bandMemberRepository.existsByUserIdAndStatusAndBandStatus(
                user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .isTrue();
    assertThat(
            bandMemberRepository.existsByUserIdAndStatusAndBandStatus(
                user.getId() + 1, BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .isFalse();
  }

  @Test
  @DisplayName("내 밴드 조회: 합류 시각 순이고, 나간 밴드·삭제된 밴드는 빠진다")
  void myBandsQuery() {
    User user = userRepository.saveAndFlush(User.signUp());
    LocalDateTime base = LocalDateTime.of(2026, 11, 1, 9, 0);
    // 저장 순서와 합류 시각을 일부러 반대로 둔다
    Band later = bandRepository.saveAndFlush(band("나중밴드", "NNNN"));
    bandMemberRepository.saveAndFlush(BandMember.member(later, user, base.plusDays(2)));
    Band earlier = bandRepository.saveAndFlush(band("먼저밴드", "PPPP"));
    bandMemberRepository.saveAndFlush(BandMember.leader(earlier, user, base));
    Band left = bandRepository.saveAndFlush(band("나간밴드", "QQQQ"));
    BandMember leftMembership =
        bandMemberRepository.saveAndFlush(BandMember.member(left, user, base.plusDays(1)));
    org.springframework.test.util.ReflectionTestUtils.setField(
        leftMembership, "status", BandMemberStatus.LEFT);
    bandMemberRepository.saveAndFlush(leftMembership);
    Band deleted = band("지운밴드2", "RRRR");
    org.springframework.test.util.ReflectionTestUtils.setField(
        deleted, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deleted);
    bandMemberRepository.saveAndFlush(BandMember.member(deleted, user, base.plusDays(3)));

    assertThat(
            bandMemberRepository.findMyBands(
                user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .extracting(member -> member.getBand().getName())
        .containsExactly("먼저밴드", "나중밴드");
  }

  @Test
  @DisplayName("내 밴드 조회: 합류 시각이 같으면 행 순서, 다른 회원의 밴드는 빠지고 밴드는 함께 읽힌다")
  void myBandsTieBreakIsolationAndFetch() {
    User user = userRepository.saveAndFlush(User.signUp());
    User other = userRepository.saveAndFlush(User.signUp());
    LocalDateTime sameTime = LocalDateTime.of(2026, 11, 1, 9, 0);
    Band first = bandRepository.saveAndFlush(band("첫밴드", "SSSS"));
    bandMemberRepository.saveAndFlush(BandMember.member(first, user, sameTime));
    Band second = bandRepository.saveAndFlush(band("둘째밴드", "TTTT"));
    bandMemberRepository.saveAndFlush(BandMember.member(second, user, sameTime));
    Band othersBand = bandRepository.saveAndFlush(band("남의밴드", "UUUU"));
    bandMemberRepository.saveAndFlush(BandMember.leader(othersBand, other, sameTime));
    // 영속성 컨텍스트를 비워, 밴드가 조회 쿼리에서 함께 읽혔는지 확인한다
    entityManager.clear();

    var myBands =
        bandMemberRepository.findMyBands(user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE);

    assertThat(myBands).allMatch(member -> Hibernate.isInitialized(member.getBand()));
    assertThat(myBands)
        .extracting(member -> member.getBand().getName())
        .containsExactly("첫밴드", "둘째밴드");
  }

  @Test
  @DisplayName("방 코드 합류 조회: 대소문자를 구분하고 삭제된 밴드의 코드는 찾지 않는다")
  void findByInviteCodeForJoin() {
    bandRepository.saveAndFlush(band("합류밴드", "GGGG"));
    Band deleted = band("지운밴드", "HHHH");
    org.springframework.test.util.ReflectionTestUtils.setField(
        deleted, "status", BandStatus.DELETED);
    bandRepository.saveAndFlush(deleted);

    assertThat(bandRepository.findForUpdateByInviteCode("GGGG", BandStatus.ACTIVE)).isPresent();
    assertThat(bandRepository.findForUpdateByInviteCode("gggg", BandStatus.ACTIVE)).isEmpty();
    assertThat(bandRepository.findForUpdateByInviteCode("HHHH", BandStatus.ACTIVE)).isEmpty();
    assertThat(bandRepository.findByInviteCodeAndStatus("GGGG", BandStatus.ACTIVE)).isPresent();
    assertThat(bandRepository.findByInviteCodeAndStatus("gggg", BandStatus.ACTIVE)).isEmpty();
    assertThat(bandRepository.findByInviteCodeAndStatus("HHHH", BandStatus.ACTIVE)).isEmpty();
  }

  @Test
  @DisplayName("현재 대표자 조회: ACTIVE LEADER만 회원을 함께 읽고 팀원·나간 대표자는 제외한다")
  void findActiveLeaderWithUser() {
    User leader = User.signUp();
    leader.updateProfile("리더닉네임", null);
    userRepository.saveAndFlush(leader);
    User member = userRepository.saveAndFlush(User.signUp());
    Band alive = bandRepository.saveAndFlush(BandFixture.band());
    Band leftOnly = bandRepository.saveAndFlush(BandFixture.band());
    LocalDateTime now = LocalDateTime.now();
    bandMemberRepository.saveAndFlush(BandMember.leader(alive, leader, now));
    bandMemberRepository.saveAndFlush(BandMember.member(alive, member, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(leftOnly, member, now));
    nativeUpdate("update band_members set status = 'LEFT' where band_id = :id", leftOnly.getId());
    entityManager.clear();

    var found =
        bandMemberRepository.findByBandIdAndRoleAndStatusWithUser(
            alive.getId(), BandRole.LEADER, BandMemberStatus.ACTIVE);

    assertThat(found).isPresent();
    assertThat(Hibernate.isInitialized(found.get().getUser())).isTrue();
    assertThat(found.get().getUser().getNickname()).isEqualTo("리더닉네임");
    assertThat(
            bandMemberRepository.findByBandIdAndRoleAndStatusWithUser(
                leftOnly.getId(), BandRole.LEADER, BandMemberStatus.ACTIVE))
        .isEmpty();
  }

  @Test
  @DisplayName("같은 밴드에 같은 회원 행은 하나뿐이고, 서비스가 그 충돌을 이미 합류로 알아본다")
  void bandUserIsUnique() {
    User user = userRepository.saveAndFlush(User.signUp());
    Band band = bandRepository.saveAndFlush(band("중복합류", "JJJJ"));
    bandMemberRepository.saveAndFlush(BandMember.member(band, user, LocalDateTime.now()));

    assertThatThrownBy(
            () ->
                bandMemberRepository.saveAndFlush(
                    BandMember.member(band, user, LocalDateTime.now())))
        .isInstanceOf(DataIntegrityViolationException.class)
        .satisfies(
            e ->
                assertThat(
                        ConstraintViolations.isViolationOf(
                            (DataIntegrityViolationException) e,
                            BandMember.BAND_USER_UNIQUE_CONSTRAINT))
                    .isTrue());
  }

  @Test
  @DisplayName("내 밴드 id는 살아 있는 밴드에 ACTIVE로 속한 것만 찾고, 나간 밴드·삭제된 밴드·남의 밴드는 뺀다")
  void activeBandIdsOfUser() {
    User user = userRepository.saveAndFlush(User.signUp());
    User other = userRepository.saveAndFlush(User.signUp());
    Band first = bandRepository.saveAndFlush(BandFixture.band());
    Band second = bandRepository.saveAndFlush(BandFixture.band());
    Band left = bandRepository.saveAndFlush(BandFixture.band());
    Band deleted = bandRepository.saveAndFlush(BandFixture.band());
    Band others = bandRepository.saveAndFlush(BandFixture.band());
    for (Band band : List.of(first, second, left, deleted)) {
      bandMemberRepository.saveAndFlush(BandMember.leader(band, user, LocalDateTime.now()));
    }
    bandMemberRepository.saveAndFlush(BandMember.leader(others, other, LocalDateTime.now()));
    // 나가기·밴드 삭제 API가 아직 없어 상태를 직접 바꾼다
    nativeUpdate("update band_members set status = 'LEFT' where band_id = :id", left.getId());
    nativeUpdate("update bands set status = 'DELETED' where id = :id", deleted.getId());

    assertThat(
            bandMemberRepository.findBandIdsByUserIdAndStatusAndBandStatus(
                user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .containsExactlyInAnyOrder(first.getId(), second.getId());
  }

  @Test
  @DisplayName("V8 SNS 링크·사진·영상: 표시 순서대로 읽고, 같은 순서 번호는 막는다")
  void snsLinksAndMediaFromV8() {
    Band band = bandRepository.saveAndFlush(BandFixture.band());
    bandSnsLinkRepository.saveAndFlush(new BandSnsLink(band, "https://b.example", 1));
    bandSnsLinkRepository.saveAndFlush(new BandSnsLink(band, "https://a.example", 0));
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.VIDEO, "https://v", 0));
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.PHOTO, "https://p1", 1));
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.PHOTO, "https://p0", 0));

    assertThat(bandSnsLinkRepository.findAllByBandIdOrderBySortOrderAsc(band.getId()))
        .extracting(BandSnsLink::getUrl)
        .containsExactly("https://a.example", "https://b.example");
    assertThat(bandMediaRepository.findAllByBandIdOrderByMediaTypeAscSortOrderAsc(band.getId()))
        .extracting(BandMedia::getMediaType, BandMedia::getUrl)
        .containsExactly(
            tuple(BandMediaType.PHOTO, "https://p0"),
            tuple(BandMediaType.PHOTO, "https://p1"),
            tuple(BandMediaType.VIDEO, "https://v"));
    assertThatThrownBy(
            () -> bandSnsLinkRepository.saveAndFlush(new BandSnsLink(band, "https://c", 0)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("V8 사진·영상: 같은 종류의 같은 순서 번호는 막고, 종류가 다르면 같은 번호를 쓸 수 있다")
  void bandMediaOrderIsUniquePerType() {
    Band band = bandRepository.saveAndFlush(BandFixture.band());
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.PHOTO, "https://p0", 0));
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.VIDEO, "https://v0", 0));

    assertThatThrownBy(
            () ->
                bandMediaRepository.saveAndFlush(
                    new BandMedia(band, BandMediaType.PHOTO, "https://p0-dup", 0)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  @DisplayName("프로필 수정: 같은 트랜잭션에서 벌크 삭제 뒤 같은 값(장르·순서 번호)으로 다시 저장해도 UNIQUE에 걸리지 않는다")
  void bulkDeleteThenResaveSameValues() {
    Band band = bandRepository.saveAndFlush(BandFixture.band());
    bandGenreRepository.saveAndFlush(new BandGenre(band, GenreCode.ROCK, null));
    bandPositionRepository.saveAndFlush(new BandPosition(band, PositionCode.VOCAL, null));
    bandSnsLinkRepository.saveAndFlush(new BandSnsLink(band, "https://a", 0));
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.PHOTO, "https://p", 0));
    bandRegionDistrictRepository.saveAndFlush(new BandRegionDistrict(band, "11440"));

    bandGenreRepository.deleteAllByBandId(band.getId());
    bandPositionRepository.deleteAllByBandId(band.getId());
    bandSnsLinkRepository.deleteAllByBandId(band.getId());
    bandMediaRepository.deleteAllByBandId(band.getId());
    bandRegionDistrictRepository.deleteAllByBandId(band.getId());
    bandGenreRepository.saveAndFlush(new BandGenre(band, GenreCode.ROCK, null));
    bandPositionRepository.saveAndFlush(new BandPosition(band, PositionCode.VOCAL, null));
    bandSnsLinkRepository.saveAndFlush(new BandSnsLink(band, "https://b", 0));
    bandMediaRepository.saveAndFlush(new BandMedia(band, BandMediaType.PHOTO, "https://q", 0));
    bandRegionDistrictRepository.saveAndFlush(new BandRegionDistrict(band, "11440"));

    assertThat(bandRegionDistrictRepository.findAllByBandIdOrderByIdAsc(band.getId()))
        .extracting(BandRegionDistrict::getDistrictCode)
        .containsExactly("11440");

    assertThat(bandSnsLinkRepository.findAllByBandIdOrderBySortOrderAsc(band.getId()))
        .extracting(BandSnsLink::getUrl)
        .containsExactly("https://b");
    assertThat(bandMediaRepository.findAllByBandIdOrderByMediaTypeAscSortOrderAsc(band.getId()))
        .extracting(BandMedia::getUrl)
        .containsExactly("https://q");
    assertThat(bandGenreRepository.findAllByBandIdOrderByIdAsc(band.getId())).hasSize(1);
    assertThat(bandPositionRepository.findAllByBandIdOrderByIdAsc(band.getId())).hasSize(1);
  }

  @Test
  @DisplayName("밴드 프로필 팀원 조회: ACTIVE 팀원만 합류 순서로, 회원을 함께 읽는다")
  void membersWithUserQuery() {
    Band band = bandRepository.saveAndFlush(BandFixture.band());
    LocalDateTime base = LocalDateTime.of(2026, 11, 1, 9, 0);
    User later = userRepository.saveAndFlush(User.signUp());
    bandMemberRepository.saveAndFlush(BandMember.member(band, later, base.plusDays(1)));
    User leader = userRepository.saveAndFlush(User.signUp());
    bandMemberRepository.saveAndFlush(BandMember.leader(band, leader, base));
    User left = userRepository.saveAndFlush(User.signUp());
    bandMemberRepository.saveAndFlush(BandMember.member(band, left, base.plusDays(2)));
    nativeUpdate("update band_members set status = 'LEFT' where user_id = :id", left.getId());
    entityManager.clear();

    List<BandMember> members =
        bandMemberRepository.findMembersWithUser(band.getId(), BandMemberStatus.ACTIVE);

    assertThat(members).allMatch(member -> Hibernate.isInitialized(member.getUser()));
    assertThat(members)
        .extracting(member -> member.getUser().getId())
        .containsExactly(leader.getId(), later.getId());
  }

  @Test
  @DisplayName("밴드별 팀원 수는 ACTIVE 팀원만 한 번에 세고, 팀원이 없는 밴드는 결과에 없다")
  void countActiveMembersByBandIds() {
    Band two = bandRepository.saveAndFlush(BandFixture.band());
    Band one = bandRepository.saveAndFlush(BandFixture.band());
    final Band empty = bandRepository.saveAndFlush(BandFixture.band());
    LocalDateTime now = LocalDateTime.now();
    bandMemberRepository.saveAndFlush(
        BandMember.leader(two, userRepository.saveAndFlush(User.signUp()), now));
    bandMemberRepository.saveAndFlush(
        BandMember.member(two, userRepository.saveAndFlush(User.signUp()), now));
    bandMemberRepository.saveAndFlush(
        BandMember.leader(one, userRepository.saveAndFlush(User.signUp()), now));
    User left = userRepository.saveAndFlush(User.signUp());
    bandMemberRepository.saveAndFlush(BandMember.member(one, left, now));
    nativeUpdate("update band_members set status = 'LEFT' where user_id = :id", left.getId());
    entityManager.clear();

    List<ActiveMemberCount> counts =
        bandMemberRepository.countByBandIds(
            List.of(two.getId(), one.getId(), empty.getId()), BandMemberStatus.ACTIVE);

    assertThat(counts)
        .extracting(ActiveMemberCount::getBandId, ActiveMemberCount::getMemberCount)
        .containsExactlyInAnyOrder(tuple(two.getId(), 2L), tuple(one.getId(), 1L));
  }

  @Test
  @DisplayName("대표자 판정은 ACTIVE 밴드의 ACTIVE LEADER만 참이고, 팀원·나간 대표자·삭제된 밴드·남의 밴드는 거짓이다")
  void isLeaderQuery() {
    User leader = userRepository.saveAndFlush(User.signUp());
    User teammate = userRepository.saveAndFlush(User.signUp());
    User leftLeader = userRepository.saveAndFlush(User.signUp());
    User deletedLeader = userRepository.saveAndFlush(User.signUp());
    Band alive = bandRepository.saveAndFlush(BandFixture.band());
    Band leftBand = bandRepository.saveAndFlush(BandFixture.band());
    Band deletedBand = bandRepository.saveAndFlush(BandFixture.band());
    Band otherBand = bandRepository.saveAndFlush(BandFixture.band());
    LocalDateTime now = LocalDateTime.now();
    bandMemberRepository.saveAndFlush(BandMember.leader(alive, leader, now));
    bandMemberRepository.saveAndFlush(BandMember.member(alive, teammate, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(leftBand, leftLeader, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(deletedBand, deletedLeader, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(otherBand, teammate, now));
    nativeUpdate("update band_members set status = 'LEFT' where band_id = :id", leftBand.getId());
    nativeUpdate("update bands set status = 'DELETED' where id = :id", deletedBand.getId());

    assertThat(isLeader(leader, alive)).isTrue();
    assertThat(isLeader(teammate, alive)).isFalse();
    assertThat(isLeader(leader, otherBand)).isFalse();
    assertThat(isLeader(leftLeader, leftBand)).isFalse();
    assertThat(isLeader(deletedLeader, deletedBand)).isFalse();
    assertThat(
            bandMemberRepository.existsByUserIdAndBandIdAndRoleAndStatusAndBandStatus(
                leader.getId(), -1L, BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE))
        .isFalse();
  }

  @Test
  @DisplayName("살아 있는 밴드의 ACTIVE 멤버만 참이고, 나간 팀원·삭제된 밴드·남의 밴드는 거짓이다")
  void existsActiveMemberQuery() {
    User member = userRepository.saveAndFlush(User.signUp());
    User leftMember = userRepository.saveAndFlush(User.signUp());
    User deletedMember = userRepository.saveAndFlush(User.signUp());
    Band alive = bandRepository.saveAndFlush(BandFixture.band());
    Band deleted = bandRepository.saveAndFlush(BandFixture.band());
    LocalDateTime now = LocalDateTime.now();
    bandMemberRepository.saveAndFlush(BandMember.member(alive, member, now));
    bandMemberRepository.saveAndFlush(BandMember.member(alive, leftMember, now));
    bandMemberRepository.saveAndFlush(BandMember.member(deleted, deletedMember, now));
    nativeUpdate("update band_members set status = 'LEFT' where user_id = :id", leftMember.getId());
    nativeUpdate("update bands set status = 'DELETED' where id = :id", deleted.getId());

    assertThat(isActiveMember(member, alive)).isTrue();
    assertThat(isActiveMember(leftMember, alive)).isFalse();
    assertThat(isActiveMember(deletedMember, deleted)).isFalse();
    assertThat(isActiveMember(member, deleted)).isFalse();
  }

  private boolean isActiveMember(User user, Band band) {
    return bandMemberRepository.existsByBandIdAndUserIdAndStatusAndBandStatus(
        band.getId(), user.getId(), BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  @Test
  @DisplayName("내가 대표자인 밴드 id는 후보 중 ACTIVE 밴드의 ACTIVE LEADER인 것만 돌려준다")
  void findLeaderBandIdsQuery() {
    User me = userRepository.saveAndFlush(User.signUp());
    User other = userRepository.saveAndFlush(User.signUp());
    Band mine = bandRepository.saveAndFlush(BandFixture.band());
    Band asMember = bandRepository.saveAndFlush(BandFixture.band());
    Band left = bandRepository.saveAndFlush(BandFixture.band());
    Band deleted = bandRepository.saveAndFlush(BandFixture.band());
    Band othersBand = bandRepository.saveAndFlush(BandFixture.band());
    Band notCandidate = bandRepository.saveAndFlush(BandFixture.band());
    LocalDateTime now = LocalDateTime.now();
    bandMemberRepository.saveAndFlush(BandMember.leader(mine, me, now));
    bandMemberRepository.saveAndFlush(BandMember.member(asMember, me, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(left, me, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(deleted, me, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(othersBand, other, now));
    bandMemberRepository.saveAndFlush(BandMember.leader(notCandidate, me, now));
    nativeUpdate("update band_members set status = 'LEFT' where band_id = :id", left.getId());
    nativeUpdate("update bands set status = 'DELETED' where id = :id", deleted.getId());

    assertThat(
            bandMemberRepository.findLeaderBandIds(
                me.getId(),
                List.of(
                    mine.getId(),
                    asMember.getId(),
                    left.getId(),
                    deleted.getId(),
                    othersBand.getId()),
                BandRole.LEADER,
                BandMemberStatus.ACTIVE,
                BandStatus.ACTIVE))
        .containsExactly(mine.getId());
  }

  private boolean isLeader(User user, Band band) {
    return bandMemberRepository.existsByUserIdAndBandIdAndRoleAndStatusAndBandStatus(
        user.getId(), band.getId(), BandRole.LEADER, BandMemberStatus.ACTIVE, BandStatus.ACTIVE);
  }

  private void nativeUpdate(String sql, Long id) {
    entityManager.createNativeQuery(sql).setParameter("id", id).executeUpdate();
  }
}
