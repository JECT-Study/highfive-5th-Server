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
      @UniqueConstraint(name = "uk_bands_invite_code", columnNames = "invite_code")
    })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Band extends BaseTimeEntity {

  // 밴드 이름 규칙 (결정 #90): 한글·영문·숫자·공백 최대 20자, 공백만으로는 불가. 이름 중복은 허용한다
  public static final int NAME_MAX_LENGTH = 20;
  public static final String NAME_REGEX = "^[가-힣a-zA-Z0-9 ]+$";
  // 밴드 소개는 필수, 최대 200자 (결정 #91)
  public static final int INTRODUCTION_MAX_LENGTH = 200;
  public static final int MEMBER_COUNT_MIN = 1;
  // 팀원 수는 정책상 제한이 없어 입력 실수만 막을 만큼 넉넉하게 둔다 (결정 #42)
  public static final int MEMBER_COUNT_MAX = 99;
  public static final int URL_MAX_LENGTH = 500;

  // 사진·SNS·영상 링크는 http·https만 받는다 (javascript:·data: 같은 주소가 다른 팀 화면에 뜨지 않게).
  // 스킴 뒤에는 호스트가 바로 와야 하고(https:///x, https://?a 거절), 공백·유니코드 공백·제어문자는 받지 않는다
  public static final String LINK_REGEX =
      "^(?i)https?://[^\\s\\p{Z}\\p{Cntrl}/?#][^\\s\\p{Z}\\p{Cntrl}]*$";
  // 대표 사진처럼 비울 수 있는 링크: 빈 문자열은 없는 것(null)으로 보고, 값이 있으면 LINK_REGEX와 같다
  public static final String OPTIONAL_LINK_REGEX =
      "^(?:|(?i)https?://[^\\s\\p{Z}\\p{Cntrl}/?#][^\\s\\p{Z}\\p{Cntrl}]*)$";
  public static final int INVITE_CODE_LENGTH = 4;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = NAME_MAX_LENGTH)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "career_level", nullable = false, length = 20)
  private CareerLevel careerLevel;

  // 생성 때 입력한 "팀원 수". 실제 앱에 합류한 인원과는 별개
  @Column(name = "declared_member_count", nullable = false)
  private int declaredMemberCount;

  @Enumerated(EnumType.STRING)
  @Column(name = "region_code", nullable = false, length = 20)
  private RegionCode regionCode;

  @Column(name = "introduction", nullable = false, length = INTRODUCTION_MAX_LENGTH)
  private String introduction;

  @Column(name = "profile_image_url", length = URL_MAX_LENGTH)
  private String profileImageUrl;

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
    this.careerLevel = careerLevel;
    this.declaredMemberCount = declaredMemberCount;
    this.regionCode = regionCode;
    this.introduction = introduction;
    this.profileImageUrl = profileImageUrl;
    this.inviteCode = inviteCode;
    this.createdByUserId = createdByUserId;
    this.status = BandStatus.ACTIVE;
  }

  // 프로필 수정 (#50): 방 코드·만든 회원·상태는 바뀌지 않는다
  public void updateProfile(
      String name,
      CareerLevel careerLevel,
      int declaredMemberCount,
      RegionCode regionCode,
      String introduction,
      String profileImageUrl) {
    this.name = name;
    this.careerLevel = careerLevel;
    this.declaredMemberCount = declaredMemberCount;
    this.regionCode = regionCode;
    this.introduction = introduction;
    this.profileImageUrl = profileImageUrl;
  }
}
