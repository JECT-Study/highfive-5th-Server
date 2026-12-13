package com.ject.highfive.global.security;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.auth.oidc.OidcTokenVerifier;
import com.ject.highfive.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 허용 출처를 설정했을 때 웹 클라이언트의 사전 요청(OPTIONS)·실제 요청이 어떻게 처리되는지 확인한다.
// 끝에 /를 붙여 넣은 값도 같은 출처로 인식하는지 함께 본다 (설정은 "https://web.example.com/")
@SpringBootTest(
    properties =
        "cors.allowed-origin-patterns=https://web.example.com/, https://*.preview.example.com")
@AutoConfigureMockMvc
class CorsTest {

  private static final String URL = "/api/v1/codes?types=GENRE";
  private static final String ALLOWED_ORIGIN = "https://web.example.com";
  private static final String PREVIEW_ORIGIN = "https://pr-12.preview.example.com";

  @Autowired MockMvc mockMvc;
  @MockitoBean RefreshTokenRepository refreshTokenRepository;
  @MockitoBean OidcTokenVerifier oidcTokenVerifier;

  private ResultActions preflight(String origin) throws Exception {
    MockHttpServletRequestBuilder request =
        options(URL)
            .header(HttpHeaders.ORIGIN, origin)
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type");
    return mockMvc.perform(request);
  }

  @Test
  @DisplayName("허용한 출처의 사전 요청은 로그인 없이 통과하고, 쿠키는 허용하지 않는다")
  void preflightFromAllowedOriginPasses() throws Exception {
    preflight(ALLOWED_ORIGIN)
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
        .andExpect(
            header()
                .string(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, "GET,POST,PUT,PATCH,DELETE,OPTIONS"))
        // 허용 헤더는 요청한 이름 그대로(소문자) 돌려준다
        .andExpect(
            header()
                .string(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                    containsStringIgnoringCase("authorization")))
        .andExpect(
            header()
                .string(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                    containsStringIgnoringCase("content-type")))
        .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
  }

  @Test
  @DisplayName("와일드카드로 허용한 미리보기 주소의 사전 요청도 통과한다")
  void preflightFromWildcardOriginPasses() throws Exception {
    preflight(PREVIEW_ORIGIN)
        .andExpect(status().isOk())
        .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, PREVIEW_ORIGIN));
  }

  @Test
  @DisplayName("허용하지 않은 출처의 사전 요청은 403으로 거절한다")
  void preflightFromUnknownOriginIsRejected() throws Exception {
    preflight("https://evil.example.org")
        .andExpect(status().isForbidden())
        .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    // 허용 출처의 상위 도메인이나 http 주소로는 우회할 수 없다
    preflight("http://web.example.com")
        .andExpect(status().isForbidden())
        .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    preflight("https://preview.example.com")
        .andExpect(status().isForbidden())
        .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
  }

  @Test
  @DisplayName("허용한 출처의 실제 요청은 401 오류 응답에도 CORS 헤더가 붙어 브라우저가 내용을 읽을 수 있다")
  void actualRequestFromAllowedOriginGetsCorsHeader() throws Exception {
    mockMvc
        .perform(get(URL).header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED_ORIGIN))
        .andExpect(jsonPath("$.code").value("AUTH_001"));
  }

  @Test
  @DisplayName("Origin이 없는 요청(모바일 앱)은 CORS와 무관하게 그대로 처리한다")
  void requestWithoutOriginIsUnaffected() throws Exception {
    mockMvc
        .perform(get(URL))
        .andExpect(status().isUnauthorized())
        .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
  }
}
