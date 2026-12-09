package com.ject.highfive.upload.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.upload.dto.UploadFileType;
import com.ject.highfive.user.entity.User;
import com.ject.highfive.user.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

// 테스트에는 버킷이 없어 가짜 주소 모드로 돈다. 입력 검증과 로그인·경로 규칙을 확인한다
@SpringBootTest
@AutoConfigureMockMvc
class UploadApiTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @Autowired UserRepository userRepository;

  // 탈퇴하지 않은 회원의 토큰이어야 인증을 통과하므로 실제로 가입시킨다
  private Long newUserId() {
    return userRepository.save(User.signUp()).getId();
  }

  private ResultActions issue(Long userId, String purpose, String contentType, Object fileSize)
      throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("purpose", purpose);
    body.put("contentType", contentType);
    body.put("fileSize", fileSize);
    var request =
        post("/api/v1/uploads/presigned-url")
            .contentType(MediaType.APPLICATION_JSON)
            .content(JSON.writeValueAsString(body));
    if (userId != null) {
      request.header(
          HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(userId));
    }
    return mockMvc.perform(request);
  }

  @Test
  @DisplayName("로그인한 회원의 경로로 업로드 주소를 준다 (밴드 사진 용도 포함)")
  void issuesForLoginUser() throws Exception {
    Long userId = newUserId();
    issue(userId, "BAND_PHOTO", "image/png", 2048)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.uploadUrl").isNotEmpty())
        .andExpect(
            jsonPath("$.data.fileUrl")
                .value(
                    Matchers.matchesRegex(
                        "https://.+/dev/bands/photos/" + userId + "/[0-9a-f-]{36}\\.png")))
        .andExpect(
            jsonPath("$.data.fileKey")
                .value(
                    Matchers.matchesRegex("dev/bands/photos/" + userId + "/[0-9a-f-]{36}\\.png")))
        .andExpect(jsonPath("$.data.expiresAt").isNotEmpty());
  }

  @Test
  @DisplayName("공연 포스터 용도는 올린 회원의 concerts/poster 경로로 준다")
  void issuesConcertPoster() throws Exception {
    Long userId = newUserId();
    issue(userId, "CONCERT_POSTER", "image/jpeg", 4096)
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.fileUrl")
                .value(
                    Matchers.matchesRegex(
                        "https://.+/dev/concerts/poster/" + userId + "/[0-9a-f-]{36}\\.jpg")));
  }

  @Test
  @DisplayName("피드 사진은 feeds/images, 피드 첨부는 feeds/files 경로로 주고 fileUrl은 fileKey로 끝난다")
  void issuesFeedFiles() throws Exception {
    Long userId = newUserId();
    issue(userId, "FEED_IMAGE", "image/jpeg", 4096)
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.fileKey")
                .value(
                    Matchers.matchesRegex("dev/feeds/images/" + userId + "/[0-9a-f-]{36}\\.jpg")));
    issue(userId, "FEED_FILE", "application/pdf", UploadFileType.FEED_FILE.getMaxFileSize())
        .andExpect(status().isOk())
        .andExpect(
            jsonPath("$.data.fileKey")
                .value(Matchers.matchesRegex("dev/feeds/files/" + userId + "/[0-9a-f-]{36}\\.pdf")))
        .andExpect(
            jsonPath("$.data.fileUrl")
                .value(
                    Matchers.matchesRegex(
                        "https://.+/dev/feeds/files/" + userId + "/[0-9a-f-]{36}\\.pdf")));
    // 피드 첨부는 문서·음원·이미지를 받는다. 한글(hwp)·음원(m4a)은 확장자를 붙인다
    issue(userId, "FEED_FILE", "application/x-hwp", 2048)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.fileKey").value(Matchers.endsWith(".hwp")));
    issue(userId, "FEED_FILE", "audio/x-m4a", 2048)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.fileKey").value(Matchers.endsWith(".m4a")));
    issue(userId, "FEED_FILE", "image/png", 2048).andExpect(status().isOk());
  }

  @Test
  @DisplayName("피드 첨부는 실행·압축 파일과 20MB 초과를 막고, 사진 용도는 문서를 막는다")
  void validatesFeedFile() throws Exception {
    Long userId = newUserId();
    issue(userId, "FEED_FILE", "application/zip", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value("contentType"))
        .andExpect(jsonPath("$.errors[0].reason").value("PDF·문서·이미지·음원 파일만 첨부할 수 있습니다."));
    issue(userId, "FEED_FILE", "application/pdf", UploadFileType.FEED_FILE.getMaxFileSize() + 1)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("fileSize"))
        .andExpect(jsonPath("$.errors[0].reason").value("첨부 파일은 20MB 이하여야 합니다."));
    // 앞뒤 공백·개행이 붙은 형식은 다듬지 않고 거절한다 (S3 서명에 원문이 들어감)
    issue(userId, "FEED_FILE", " application/pdf ", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("contentType"));
    issue(userId, "FEED_FILE", "application/pdf\r\n", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("contentType"));
    issue(userId, "FEED_IMAGE", " image/jpeg", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("contentType"));
    // 기기마다 다른 음원 MIME 별칭도 받는다
    issue(userId, "FEED_FILE", "audio/mp3", 2048)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.fileKey").value(Matchers.endsWith(".mp3")));
    issue(userId, "FEED_IMAGE", "application/pdf", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("contentType"))
        .andExpect(jsonPath("$.errors[0].reason").value("이미지 파일만 올릴 수 있습니다."));
    issue(userId, "FEED_IMAGE", "image/jpeg", UploadFileType.IMAGE.getMaxFileSize() + 1)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].reason").value("사진은 10MB 이하여야 합니다."));
  }

  @Test
  @DisplayName("이미지가 아니거나 10MB를 넘거나 없는 용도면 COMMON_004, 로그인하지 않았으면 401")
  void validatesRequest() throws Exception {
    Long userId = newUserId();
    issue(userId, "USER_PROFILE", "application/pdf", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("contentType"));
    // 빈 형식은 오류 하나만 (필수 메시지)
    issue(userId, "USER_PROFILE", "", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].reason").value("파일 형식은 필수입니다."));
    issue(userId, "USER_PROFILE", "image/jpeg", UploadFileType.IMAGE.getMaxFileSize() + 1)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("fileSize"));
    issue(userId, "USER_PROFILE", "image/jpeg", UploadFileType.IMAGE.getMaxFileSize())
        .andExpect(status().isOk());
    issue(userId, "UNKNOWN_PURPOSE", "image/jpeg", 2048).andExpect(status().isBadRequest());
    issue(null, "USER_PROFILE", "image/jpeg", 2048).andExpect(status().isUnauthorized());
  }
}
