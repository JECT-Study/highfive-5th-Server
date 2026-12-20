package com.ject.highfive.upload.validation;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.feed.controller.FeedController;
import com.ject.highfive.feed.service.FeedService;
import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.support.WebMvcSecurityConfig;
import com.ject.highfive.upload.config.UploadConfig;
import com.ject.highfive.user.controller.UserController;
import com.ject.highfive.user.service.TermService;
import com.ject.highfive.user.service.UserNotificationSettingService;
import com.ject.highfive.user.service.UserProfileService;
import com.ject.highfive.user.service.UserWithdrawalService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

// CloudFront 주소를 설정한 환경에서 저장 API가 다른 주소의 사진을 실제로 막는지 확인한다
// (검증기가 Spring에서 설정을 주입받아 MVC의 @Valid로 도는지). 서비스 전에 막히므로 웹 계층만 띄운다
@WebMvcTest(controllers = {UserController.class, FeedController.class})
@Import({WebMvcSecurityConfig.class, UploadConfig.class})
@TestPropertySource(properties = "upload.public-base-url=https://d1.cloudfront.net")
class UploadedImageUrlApiTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired MockMvc mockMvc;
  @Autowired JwtTokenProvider jwtTokenProvider;
  @MockitoBean UserProfileService userProfileService;
  @MockitoBean TermService termService;
  @MockitoBean UserWithdrawalService userWithdrawalService;
  @MockitoBean UserNotificationSettingService userNotificationSettingService;
  @MockitoBean FeedService feedService;

  @Test
  @DisplayName("개인 프로필 저장에 업로드하지 않은 주소를 넣으면 COMMON_004")
  void rejectsForeignImageUrl() throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("nickname", "두현");
    body.put("genreCodes", List.of("ROCK"));
    body.put("positionCodes", List.of("VOCAL"));
    body.put("profileImageUrl", "https://evil.example.com/dev/users/profile/41/a.jpg");

    mockMvc
        .perform(
            put("/api/v1/users/me/profile")
                .header(
                    HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(41L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].field").value("profileImageUrl"));
  }

  @Test
  @DisplayName("피드 작성에 다른 용도·형식의 fileKey를 넣으면 서비스 전에 COMMON_004 (사진·첨부 각각)")
  void rejectsForeignFeedFileKeys() throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("isNotice", false);
    body.put("visibility", "ALL");
    body.put("title", "제목");
    body.put("body", "본문");
    // 첨부 용도로 올린 키를 사진에, 예전 형식 키를 첨부에 넣는다
    body.put("imageFileKeys", List.of("dev/feeds/files/41/a.pdf"));
    body.put("attachments", List.of(Map.of("fileKey", "feed/setlist.pdf", "fileName", "a.pdf")));

    mockMvc
        .perform(
            post("/api/v1/concerts/1/feeds")
                .header(
                    HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.createAccessToken(41L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors.length()").value(2))
        .andExpect(
            jsonPath("$.errors[*].field")
                .value(containsInAnyOrder("imageFileKeys[0]", "attachments[0].fileKey")));
  }
}
