package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.BandProfileResponse;
import com.ject.highfive.band.dto.BandUpdateRequest;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandMediaType;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.entity.BandRegionDistrict;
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
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 밴드 프로필 수정 (#50): 지금 속한 팀원이면 대표자·팀원 누구나 고칠 수 있다
@Service
@RequiredArgsConstructor
public class BandProfileUpdateService {

  private final BandRepository bandRepository;
  private final BandMemberRepository bandMemberRepository;
  private final BandGenreRepository bandGenreRepository;
  private final BandPositionRepository bandPositionRepository;
  private final BandRegionDistrictRepository bandRegionDistrictRepository;
  private final BandSnsLinkRepository bandSnsLinkRepository;
  private final BandMediaRepository bandMediaRepository;
  private final BandProfileService bandProfileService;

  // 모든 항목을 요청 값으로 통째로 바꾸고, 바뀐 프로필을 조회 API와 같은 형태로 돌려준다
  @Transactional
  public BandProfileResponse update(Long userId, Long bandId, BandUpdateRequest request) {
    // TODO: 가입 중(PENDING, 약관·프로필 미완료)·탈퇴 회원 차단 (결정 #53 FE 확인 후 공통 가드로 일괄 적용)
    // TODO: 대표 사진·사진 주소는 이미지 저장소(CloudFront) 주소만 허용한다 (JECT-247 저장소 구성 후)
    // 밴드 행을 잠가 같은 밴드의 동시 수정을 차례대로 처리한다 (목록을 지우고 다시 저장하므로)
    Band band =
        bandRepository
            .findForUpdate(bandId, BandStatus.ACTIVE)
            .orElseThrow(() -> new BusinessException(BandErrorCode.BAND_NOT_FOUND));
    boolean isMember =
        bandMemberRepository
            .findByBandIdAndUserId(bandId, userId)
            .filter(BandMember::isActive)
            .isPresent();
    if (!isMember) {
      throw new BusinessException(AuthErrorCode.FORBIDDEN);
    }
    band.updateProfile(
        request.trimmedName(),
        request.career(),
        request.memberCount(),
        request.region(),
        request.trimmedIntroduction(),
        request.profileImageUrlOrNull());
    deleteLists(band.getId());
    String genreCustomName = request.trimmedGenreCustomName();
    String positionCustomName = request.trimmedPositionCustomName();
    List<BandGenre> genres =
        bandGenreRepository.saveAll(
            request.genres().stream()
                .map(genre -> new BandGenre(band, genre, genreCustomName))
                .toList());
    List<BandPosition> positions =
        bandPositionRepository.saveAll(
            request.positions().stream()
                .map(position -> new BandPosition(band, position, positionCustomName))
                .toList());
    // 시·도를 바꾸면 이전 시·도의 시·군·구는 남지 않는다 (요청이 새 시·도의 값으로 함께 온다, 결정 BE-DEC-94)
    List<BandRegionDistrict> districts =
        bandRegionDistrictRepository.saveAll(
            request.districts().stream()
                .map(district -> new BandRegionDistrict(band, district))
                .toList());
    List<String> links = request.snsLinksOrEmpty();
    List<BandSnsLink> snsLinks =
        bandSnsLinkRepository.saveAll(
            IntStream.range(0, links.size())
                .mapToObj(order -> new BandSnsLink(band, links.get(order), order))
                .toList());
    List<BandMedia> media = new ArrayList<>();
    media.addAll(
        bandMediaRepository.saveAll(media(band, BandMediaType.PHOTO, request.photosOrEmpty())));
    media.addAll(
        bandMediaRepository.saveAll(media(band, BandMediaType.VIDEO, request.videosOrEmpty())));
    // 방금 저장한 값으로 응답을 만들어 같은 행을 다시 조회하지 않는다 (팀원·팀원 포지션만 읽음)
    return bandProfileService.assemble(userId, band, genres, positions, districts, snsLinks, media);
  }

  // 목록은 지우고 다시 저장한다. 벌크 DELETE라 바로 실행돼 같은 값으로 다시 저장해도 UNIQUE에 걸리지 않는다
  private void deleteLists(Long bandId) {
    bandGenreRepository.deleteAllByBandId(bandId);
    bandPositionRepository.deleteAllByBandId(bandId);
    bandRegionDistrictRepository.deleteAllByBandId(bandId);
    bandSnsLinkRepository.deleteAllByBandId(bandId);
    bandMediaRepository.deleteAllByBandId(bandId);
  }

  // 목록의 순서가 곧 표시 순서다 (sort_order 0부터)
  private static List<BandMedia> media(Band band, BandMediaType type, List<String> urls) {
    return IntStream.range(0, urls.size())
        .mapToObj(order -> new BandMedia(band, type, urls.get(order), order))
        .toList();
  }
}
