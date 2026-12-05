package com.ject.highfive.upload.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.global.security.jwt.JwtTokenProvider;
import com.ject.highfive.upload.dto.PresignedUrlRequest;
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
    issue(41L, "BAND_PHOTO", "image/png", 2048)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.uploadUrl").isNotEmpty())
        .andExpect(
            jsonPath("$.data.fileUrl")
                .value(Matchers.matchesRegex("https://.+/dev/bands/photos/41/[0-9a-f-]{36}\\.png")))
        .andExpect(jsonPath("$.data.expiresAt").isNotEmpty());
  }

  @Test
  @DisplayName("이미지가 아니거나 10MB를 넘거나 없는 용도면 COMMON_004, 로그인하지 않았으면 401")
  void validatesRequest() throws Exception {
    issue(41L, "USER_PROFILE", "application/pdf", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("COMMON_004"))
        .andExpect(jsonPath("$.errors[0].field").value("contentType"));
    // 빈 형식은 오류 하나만 (필수 메시지)
    issue(41L, "USER_PROFILE", "", 2048)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.length()").value(1))
        .andExpect(jsonPath("$.errors[0].reason").value("파일 형식은 필수입니다."));
    issue(41L, "USER_PROFILE", "image/jpeg", PresignedUrlRequest.MAX_FILE_SIZE + 1)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("fileSize"));
    issue(41L, "USER_PROFILE", "image/jpeg", PresignedUrlRequest.MAX_FILE_SIZE)
        .andExpect(status().isOk());
    issue(41L, "CONCERT_POSTER", "image/jpeg", 2048).andExpect(status().isBadRequest());
    issue(null, "USER_PROFILE", "image/jpeg", 2048).andExpect(status().isUnauthorized());
  }
}
