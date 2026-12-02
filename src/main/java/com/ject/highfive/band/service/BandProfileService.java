package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.BandProfileResponse;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandMemberStatus;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.entity.BandRegionDistrict;
import com.ject.highfive.band.entity.BandRole;
import com.ject.highfive.band.entity.BandSnsLink;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMediaRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandPositionRepository;
import com.ject.highfive.band.repository.BandRegionDistrictRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.repository.BandSnsLinkRepository;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.user.entity.UserPosition;
import com.ject.highfive.user.repository.UserPositionRepository;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 밴드 프로필 조회 (#6): 내 밴드·모집 공고·참여 팀 정보에서 연다. 로그인한 회원 누구나 볼 수 있다
@Service
@RequiredArgsConstructor
public class BandProfileService {

  // 대표자를 먼저 보여 주고, 나머지는 조회 순서(합류한 순서)를 그대로 둔다
  private static final Comparator<BandMember> LEADER_FIRST =
      Comparator.comparing(member -> member.getRole() != BandRole.LEADER);

  private final BandRepository bandRepository;
  private final BandMemberRepository bandMemberRepository;
  private final BandGenreRepository bandGenreRepository;
  private final BandPositionRepository bandPositionRepository;
  private final BandRegionDistrictRepository bandRegionDistrictRepository;
  private final BandSnsLinkRepository bandSnsLinkRepository;
  private final BandMediaRepository bandMediaRepository;
  private final UserPositionRepository userPositionRepository;

  @Transactional(readOnly = true)
  public BandProfileResponse getProfile(Long viewerId, Long bandId) {
    // TODO: 가입 중(PENDING, 약관·프로필 미완료)·탈퇴 회원 차단 (결정 #53 FE 확인 후 공통 가드로 일괄 적용)
    Band band =
        bandRepository
            .findByIdAndStatus(bandId, BandStatus.ACTIVE)
            .orElseThrow(() -> new BusinessException(BandErrorCode.BAND_NOT_FOUND));
    return assemble(
        viewerId,
        band,
        bandGenreRepository.findAllByBandIdOrderByIdAsc(bandId),
        bandPositionRepository.findAllByBandIdOrderByIdAsc(bandId),
        bandRegionDistrictRepository.findAllByBandIdOrderByIdAsc(bandId),
        bandSnsLinkRepository.findAllByBandIdOrderBySortOrderAsc(bandId),
        bandMediaRepository.findAllByBandIdOrderByMediaTypeAscSortOrderAsc(bandId));
  }

  // 밴드와 목록은 받은 그대로 쓰고, 팀원·팀원 포지션만 읽어 응답을 만든다.
  // 프로필 수정은 방금 저장한 목록을 넘겨 같은 값을 다시 조회하지 않는다 (호출하는 쪽의 트랜잭션 안에서 부른다)
  BandProfileResponse assemble(
      Long viewerId,
      Band band,
      List<BandGenre> genres,
      List<BandPosition> positions,
      List<BandRegionDistrict> districts,
      List<BandSnsLink> snsLinks,
      List<BandMedia> media) {
    List<BandMember> memberships =
        bandMemberRepository.findMembersWithUser(band.getId(), BandMemberStatus.ACTIVE).stream()
            .sorted(LEADER_FIRST)
            .toList();
    Map<Long, List<UserPosition>> positionsByUserId = positionsOf(memberships);
    List<BandProfileResponse.Member> members =
        memberships.stream()
            .map(
                member ->
                    BandProfileResponse.Member.of(
                        member,
                        positionsByUserId.getOrDefault(member.getUser().getId(), List.of())))
            .toList();
    BandMember myMembership =
        memberships.stream()
            .filter(member -> member.getUser().getId().equals(viewerId))
            .findFirst()
            .orElse(null);
    return BandProfileResponse.of(
        band, genres, positions, districts, snsLinks, media, members, myMembership);
  }

  // 팀원들의 개인 프로필 포지션을 한 번에 읽어 회원별로 나눈다. 팀원이 없으면 조회하지 않는다
  private Map<Long, List<UserPosition>> positionsOf(List<BandMember> memberships) {
    if (memberships.isEmpty()) {
      return Map.of();
    }
    return userPositionRepository
        .findAllByUserIdInOrderByIdAsc(
            memberships.stream().map(member -> member.getUser().getId()).toList())
        .stream()
        .collect(Collectors.groupingBy(position -> position.getUser().getId()));
  }
}
