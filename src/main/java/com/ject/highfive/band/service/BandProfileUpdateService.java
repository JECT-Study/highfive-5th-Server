package com.ject.highfive.band.service;

import com.ject.highfive.band.dto.BandProfileResponse;
import com.ject.highfive.band.dto.BandUpdateRequest;
import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandGenre;
import com.ject.highfive.band.entity.BandMedia;
import com.ject.highfive.band.entity.BandMediaType;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.entity.BandPosition;
import com.ject.highfive.band.entity.BandSnsLink;
import com.ject.highfive.band.entity.BandStatus;
import com.ject.highfive.band.exception.BandErrorCode;
import com.ject.highfive.band.repository.BandGenreRepository;
import com.ject.highfive.band.repository.BandMediaRepository;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandPositionRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.band.repository.BandSnsLinkRepository;
import com.ject.highfive.global.exception.AuthErrorCode;
import com.ject.highfive.global.exception.BusinessException;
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
    replaceGenresAndPositions(band, request);
    replaceSnsLinksAndMedia(band, request);
    return bandProfileService.getProfile(userId, bandId);
  }

  private void replaceGenresAndPositions(Band band, BandUpdateRequest request) {
    bandGenreRepository.deleteAllByBandId(band.getId());
    bandPositionRepository.deleteAllByBandId(band.getId());
    String genreCustomName = request.trimmedGenreCustomName();
    String positionCustomName = request.trimmedPositionCustomName();
    bandGenreRepository.saveAll(
        request.genres().stream()
            .map(genre -> new BandGenre(band, genre, genreCustomName))
            .toList());
    bandPositionRepository.saveAll(
        request.positions().stream()
            .map(position -> new BandPosition(band, position, positionCustomName))
            .toList());
  }

  // 목록의 순서가 곧 표시 순서다 (sort_order 0부터)
  private void replaceSnsLinksAndMedia(Band band, BandUpdateRequest request) {
    bandSnsLinkRepository.deleteAllByBandId(band.getId());
    bandMediaRepository.deleteAllByBandId(band.getId());
    List<String> snsLinks = request.snsLinksOrEmpty();
    bandSnsLinkRepository.saveAll(
        IntStream.range(0, snsLinks.size())
            .mapToObj(order -> new BandSnsLink(band, snsLinks.get(order), order))
            .toList());
    bandMediaRepository.saveAll(media(band, BandMediaType.PHOTO, request.photosOrEmpty()));
    bandMediaRepository.saveAll(media(band, BandMediaType.VIDEO, request.videosOrEmpty()));
  }

  private static List<BandMedia> media(Band band, BandMediaType type, List<String> urls) {
    return IntStream.range(0, urls.size())
        .mapToObj(order -> new BandMedia(band, type, urls.get(order), order))
        .toList();
  }
}
