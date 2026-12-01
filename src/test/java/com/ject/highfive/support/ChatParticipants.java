package com.ject.highfive.support;

import com.ject.highfive.band.entity.Band;
import com.ject.highfive.band.entity.BandMember;
import com.ject.highfive.band.repository.BandMemberRepository;
import com.ject.highfive.band.repository.BandRepository;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.time.LocalDateTime;

// 채팅 테스트용 실제 회원·밴드. 공고 밴드(대표자), 문의 밴드(대표자·팀원), 상관없는 밴드(대표자)
public record ChatParticipants(
    Long hostUser,
    Long hostBand,
    Long inquirerUser,
    Long inquirerBand,
    Long inquirerMember,
    Long outsiderUser,
    Long outsiderBand) {

  public static ChatParticipants create(
      UserRepository userRepository,
      BandRepository bandRepository,
      BandMemberRepository bandMemberRepository) {
    LocalDateTime now = LocalDateTime.now();
    User host = userRepository.save(User.signUp());
    User inquirer = userRepository.save(User.signUp());
    User member = userRepository.save(User.signUp());
    User outsider = userRepository.save(User.signUp());
    Band hostBand = bandRepository.save(BandFixture.band());
    Band inquirerBand = bandRepository.save(BandFixture.band());
    Band outsiderBand = bandRepository.save(BandFixture.band());
    bandMemberRepository.save(BandMember.leader(hostBand, host, now));
    bandMemberRepository.save(BandMember.leader(inquirerBand, inquirer, now));
    bandMemberRepository.save(BandMember.member(inquirerBand, member, now));
    bandMemberRepository.save(BandMember.leader(outsiderBand, outsider, now));
    return new ChatParticipants(
        host.getId(),
        hostBand.getId(),
        inquirer.getId(),
        inquirerBand.getId(),
        member.getId(),
        outsider.getId(),
        outsiderBand.getId());
  }
}
