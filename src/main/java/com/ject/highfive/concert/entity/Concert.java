package com.ject.highfive.concert.entity;

import com.ject.highfive.concert.exception.ConcertErrorCode;
import com.ject.highfive.global.common.entity.BaseTimeEntity;
import com.ject.highfive.global.exception.BusinessException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OptimisticLock;

@Getter
@Entity
@Table(name = "concerts")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Concert extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "host_band_id", nullable = false)
  private Long hostBandId;

  @Column(name = "created_by", nullable = false)
  private Long createdBy;

  @Column(name = "updated_by", nullable = false)
  private Long updatedBy;

  // 수정 화면을 연 뒤 다른 멤버가 먼저 고쳤는지 확인한다 (의사결정 D12). Hibernate가 수정마다 1씩 올린다
  @Version
  @Column(name = "version", nullable = false)
  private Long version;

  @Column(name = "title", nullable = false, length = 100)
  private String title;

  @Column(name = "recruit_team_count", nullable = false)
  private int recruitTeamCount;

  @Column(name = "perform_date")
  private LocalDate performDate;

  @Column(name = "start_time")
  private LocalTime startTime;

  @Column(name = "end_time")
  private LocalTime endTime;

  @Column(name = "region", length = 50)
  private String region;

  @Column(name = "place", length = 100)
  private String place;

  @Column(name = "address", length = 200)
  private String address;

  // 카카오 장소 검색의 y(위도)·x(경도). 앱이 보낸 값을 저장만 한다. 장소가 미정이면 둘 다 null
  @Column(name = "latitude", precision = 10, scale = 7)
  private BigDecimal latitude;

  @Column(name = "longitude", precision = 10, scale = 7)
  private BigDecimal longitude;

  @Column(name = "rental_fee")
  private Integer rentalFee;

  // 업로드 API가 돌려준 fileUrl (프로필 사진 profileImageUrl과 같은 방식)
  @Column(name = "poster_image_url", length = 500)
  private String posterImageUrl;

  @Column(name = "apply_url", length = 500)
  private String applyUrl;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private ConcertStatus status;

  // 목록(2.5)에서 페이지의 공연 장르를 한 번에 읽는다 (스펙 221 4.5)
  @BatchSize(size = 100)
  @Getter(AccessLevel.NONE)
  // 장르만 바꿔도 version이 올라야 한다 (D12). 이 컬렉션은 mappedBy라 따로 지정하지 않으면 안 오른다
  @OptimisticLock(excluded = false)
  @OneToMany(mappedBy = "concert", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<ConcertGenre> genres = new ArrayList<>();

  @Column(name = "deleted_at")
  private LocalDateTime deletedAt;

  @Builder
  private Concert(
      Long hostBandId,
      Long createdBy,
      String title,
      int recruitTeamCount,
      LocalDate performDate,
      LocalTime startTime,
      LocalTime endTime,
      String region,
      String place,
      String address,
      BigDecimal latitude,
      BigDecimal longitude,
      Integer rentalFee,
      String posterImageUrl,
      Collection<Genre> genres,
      String genreCustomName) {
    this.hostBandId = hostBandId;
    this.createdBy = createdBy;
    this.updatedBy = createdBy;
    this.title = title;
    this.recruitTeamCount = recruitTeamCount;
    this.performDate = performDate;
    this.startTime = startTime;
    this.endTime = endTime;
    this.region = region;
    this.place = place;
    this.address = address;
    this.latitude = scaled(latitude);
    this.longitude = scaled(longitude);
    this.rentalFee = rentalFee;
    this.posterImageUrl = posterImageUrl;
    this.status = ConcertStatus.PREPARING;
    changeGenres(genres, genreCustomName);
  }

  // 카카오는 좌표를 소수 12자리 넘게 주므로 컬럼(소수 7자리, 약 1cm)에 맞춰 반올림한다
  private static BigDecimal scaled(BigDecimal coordinate) {
    return coordinate == null ? null : coordinate.setScale(7, RoundingMode.HALF_UP);
  }

  // HashSet은 JVM마다 순서가 달라져 화면 순서가 흔들린다. enum 선언 순서로 정렬해 돌려준다
  public SortedSet<Genre> getGenres() {
    return Collections.unmodifiableSortedSet(
        genres.stream()
            .map(ConcertGenre::getGenreCode)
            .collect(Collectors.toCollection(TreeSet::new)));
  }

  // 직접 입력 값은 ETC 행에만 있다. 기존 ETC 공연(값 없음)은 null
  public String getGenreCustomName() {
    return genres.stream()
        .filter(row -> row.getGenreCode() == Genre.ETC)
        .findFirst()
        .map(ConcertGenre::getCustomName)
        .orElse(null);
  }

  // PUT 전체 교체(API 명세 Q5)라 선택 값이 null이면 미정으로 지운다.
  // 장르를 먼저 바꿔, 장르가 거부되면 다른 필드도 바뀌지 않게 한다
  public void update(
      String title,
      Collection<Genre> genres,
      String genreCustomName,
      int recruitTeamCount,
      LocalDate performDate,
      LocalTime startTime,
      LocalTime endTime,
      String place,
      String address,
      String region,
      BigDecimal latitude,
      BigDecimal longitude,
      Integer rentalFee,
      String posterImageUrl,
      Long updatedBy) {
    changeGenres(genres, genreCustomName);
    this.title = title;
    this.recruitTeamCount = recruitTeamCount;
    this.performDate = performDate;
    this.startTime = startTime;
    this.endTime = endTime;
    this.place = place;
    this.address = address;
    this.region = region;
    this.latitude = scaled(latitude);
    this.longitude = scaled(longitude);
    this.rentalFee = rentalFee;
    this.posterImageUrl = posterImageUrl;
    this.updatedBy = updatedBy;
  }

  // 빠진 코드의 행은 지워지고(hard delete, 의사결정 D9) 남는 코드의 행은 그대로 두며,
  // 같은 코드를 지웠다 다시 넣지 않아 UNIQUE에 걸리지 않는다
  public void changeGenres(Collection<Genre> requested, String genreCustomName) {
    if (requested == null || requested.isEmpty() || requested.stream().anyMatch(Objects::isNull)) {
      throw new IllegalArgumentException("공연 장르는 null 없이 하나 이상이어야 합니다.");
    }
    Set<Genre> wanted = new HashSet<>(requested);
    genres.removeIf(row -> !wanted.contains(row.getGenreCode()));
    List<ConcertGenre> renamed = new ArrayList<>();
    for (ConcertGenre row : genres) {
      if (row.changeCustomName(genreCustomName)) {
        renamed.add(row);
      }
      wanted.remove(row.getGenreCode());
    }
    // 자식 행의 값만 바뀌면 컬렉션도 Concert도 dirty가 아니라 version이 안 오른다 (D12).
    // 같은 행을 뺐다 다시 넣어 컬렉션을 dirty로 만든다 (inverse라 SQL은 나가지 않는다)
    renamed.forEach(
        row -> {
          genres.remove(row);
          genres.add(row);
        });
    wanted.forEach(code -> genres.add(new ConcertGenre(this, code, genreCustomName)));
  }

  // 티켓 신청 페이지를 만들면 공연 카드가 판매 중이 된다 (#31)
  public void startSelling() {
    this.status = ConcertStatus.SELLING;
  }

  // 딸린 공고·피드·일정·라인업은 지우지 않는다. 조회가 삭제된 공연을 빼므로 함께 사라져 보인다 (D6, D15)
  public void delete(LocalDateTime now) {
    this.deletedAt = now;
  }

  // 공연 날짜가 지나면(다음 날 0시부터) 끝난 공연으로 본다. 날짜가 미정이면 끝나지 않았다.
  // status의 ENDED는 따로 바꾸지 않으므로 날짜로 계산한다
  public boolean hasEnded(LocalDate today) {
    return performDate != null && today.isAfter(performDate);
  }

  // 끝난 공연은 읽기 전용이다 (#23). 삭제는 막지 않으므로 삭제 흐름은 부르지 않는다
  public void checkNotEnded(LocalDate today) {
    if (hasEnded(today)) {
      throw new BusinessException(ConcertErrorCode.CONCERT_ENDED);
    }
  }

  // 날짜나 시작 시간이 미정이면 null
  public LocalDateTime performStartAt() {
    if (performDate == null || startTime == null) {
      return null;
    }
    return performDate.atTime(startTime);
  }
}
