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
import java.util.Locale;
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

  // 밴드 이름 규칙: 한글·영문·숫자·공백 최대 20자, 공백만으로는 불가. 이름 중복은 허용한다
  public static final int NAME_MAX_LENGTH = 20;
  public static final String NAME_REGEX = "^[가-힣a-zA-Z0-9 ]+$";
  // 밴드 소개는 필수, 최대 200자
  public static final int INTRODUCTION_MAX_LENGTH = 200;
  public static final int URL_MAX_LENGTH = 500;
  public static final int INVITE_CODE_LENGTH = 4;
  // 복사해 붙인 앞뒤 공백·탭·줄바꿈을 허용하되 지나치게 긴 입력은 막는다
  public static final int INVITE_CODE_INPUT_MAX_LENGTH = 20;
  public static final String INVITE_CODE_PATTERN = "^\\s*[A-Za-z0-9]{4}\\s*$";
  public static final String INVITE_CODE_FORMAT_MESSAGE = "방 코드는 영문·숫자 4자리여야 합니다.";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = NAME_MAX_LENGTH)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "career_level", nullable = false, length = 20)
  private CareerLevel careerLevel;

  @Enumerated(EnumType.STRING)
  @Column(name = "region_code", nullable = false, length = 20)
  private RegionCode regionCode;

  @Column(name = "introduction", nullable = false, length = INTRODUCTION_MAX_LENGTH)
  private String introduction;

  @Column(name = "profile_image_url", length = URL_MAX_LENGTH)
  private String profileImageUrl;

  // 방 코드: 영문 대문자+숫자 4자리. 만들 때 한 번 발급되고 바뀌지 않는다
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
      RegionCode regionCode,
      String introduction,
      String profileImageUrl,
      String inviteCode,
      Long createdByUserId) {
    this.name = name;
    this.careerLevel = careerLevel;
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
      RegionCode regionCode,
      String introduction,
      String profileImageUrl) {
    this.name = name;
    this.careerLevel = careerLevel;
    this.regionCode = regionCode;
    this.introduction = introduction;
    this.profileImageUrl = profileImageUrl;
  }

  // 방 코드 검증을 통과한 뒤 앞뒤 공백을 빼고 대문자로 맞춘다 (발급 코드는 항상 대문자)
  public static String normalizeInviteCode(String inviteCode) {
    return inviteCode.trim().toUpperCase(Locale.ROOT);
  }

  // 혼자 남은 대표자가 탈퇴하면 밴드도 삭제한다. 삭제된 밴드는 목록·권한 판단에서 빠진다
  public void delete(LocalDateTime now) {
    if (status == BandStatus.DELETED) {
      throw new IllegalStateException("이미 삭제된 밴드입니다.");
    }
    this.status = BandStatus.DELETED;
    this.deletedAt = now;
  }
}
