package com.ject.highfive.band.entity;

import com.ject.highfive.code.entity.CareerLevel;
import com.ject.highfive.code.entity.RegionCode;
import com.ject.highfive.global.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 밴드 프로필 본체 + 방 코드. 소속·역할은 BandMember, 장르·포지션은 BandGenre·BandPosition
@Getter
@Entity
@Table(
    name = "bands",
    uniqueConstraints = {
      @UniqueConstraint(name = Band.ACTIVE_NAME_UNIQUE_CONSTRAINT, columnNames = "active_name"),
      @UniqueConstraint(name = "uk_bands_invite_code", columnNames = "invite_code")
    })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Band extends BaseTimeEntity {

  // 밴드 이름 규칙 (결정 #90): 한글·영문·숫자 1~10자, 살아 있는 밴드끼리 중복 불가, 대소문자 구분
  public static final int NAME_MAX_LENGTH = 10;
  public static final String NAME_REGEX = "^[가-힣a-zA-Z0-9]+$";
  public static final String ACTIVE_NAME_UNIQUE_CONSTRAINT = "uk_bands_active_name";
  public static final int INTRODUCTION_MAX_LENGTH = 200;
  public static final int MEMBER_COUNT_MIN = 1;
  public static final int MEMBER_COUNT_MAX = 20;
  public static final int URL_MAX_LENGTH = 500;
  public static final int INVITE_CODE_LENGTH = 4;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, columnDefinition = "varchar(10) collate utf8mb4_bin")
  private String name;

  // 살아 있는 밴드만 이름 값을 갖는다. MySQL에 부분 UNIQUE가 없어 이 컬럼의 UNIQUE로 살아 있는 밴드끼리의
  // 이름 중복을 막고, 삭제하면 NULL로 비워 그 이름을 다시 쓸 수 있게 한다 (공고 active_concert_id와 같은 방식)
  @Column(name = "active_name", columnDefinition = "varchar(10) collate utf8mb4_bin")
  private String activeName;

  @Enumerated(EnumType.STRING)
  @Column(name = "career_level", nullable = false, length = 20)
  private CareerLevel careerLevel;

  // 생성 때 입력한 "팀원 수". 실제 앱에 합류한 인원과는 별개
  @Column(name = "declared_member_count", nullable = false)
  private int declaredMemberCount;

  @Enumerated(EnumType.STRING)
  @Column(name = "region_code", nullable = false, length = 20)
  private RegionCode regionCode;

  @Column(name = "introduction", length = INTRODUCTION_MAX_LENGTH)
  private String introduction;

  @Column(name = "profile_image_url", length = URL_MAX_LENGTH)
  private String profileImageUrl;

  @Column(name = "sns_url", length = URL_MAX_LENGTH)
  private String snsUrl;

  // 방 코드: 영문 대문자+숫자 4자리. 만들 때 한 번 발급되고 바뀌지 않는다 (결정 #70)
  @Column(
      name = "invite_code",
      nullable = false,
      columnDefinition = "varchar(4) collate utf8mb4_bin")
  private String inviteCode;

  @Column(name = "created_by_user_id", nullable = false)
  private Long createdByUserId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private BandStatus status;

  @Column(name = "deleted_at")
  private LocalDateTime deletedAt;

  @Builder
  private Band(
      String name,
      CareerLevel careerLevel,
      int declaredMemberCount,
      RegionCode regionCode,
      String introduction,
      String profileImageUrl,
      String inviteCode,
      Long createdByUserId) {
    this.name = name;
    this.activeName = name;
    this.careerLevel = careerLevel;
    this.declaredMemberCount = declaredMemberCount;
    this.regionCode = regionCode;
    this.introduction = introduction;
    this.profileImageUrl = profileImageUrl;
    this.inviteCode = inviteCode;
    this.createdByUserId = createdByUserId;
    this.status = BandStatus.ACTIVE;
  }
}
