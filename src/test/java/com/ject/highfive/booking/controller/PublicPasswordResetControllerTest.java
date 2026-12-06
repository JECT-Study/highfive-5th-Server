package com.ject.highfive.booking.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.booking.service.PasswordResetService;
import com.ject.highfive.support.WebMvcSecurityConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PublicPasswordResetController.class)
@Import(WebMvcSecurityConfig.class)
class PublicPasswordResetControllerTest {

  private static final String URL = "/api/v1/public/ticket-pages/{slug}/password-reset";

  @Autowired MockMvc mockMvc;
  @MockitoBean PasswordResetService passwordResetService;

  @Test
  @DisplayName("로그인 없이 인증번호를 받을 수 있다")
  void sendsCodeWithoutLogin() throws Exception {
    mockMvc
        .perform(
            post(URL + "/code", "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"010-1234-5678\"}"))
        .andExpect(status().isOk());
  }

  @Test
  @DisplayName("인증번호가 6자리 숫자가 아니면 400")
  void rejectsInvalidCode() throws Exception {
    mockMvc
        .perform(
            post(URL + "/verify", "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"010-1234-5678\",\"code\":\"12\"}"))
        .andExpect(status().isBadRequest());
  }
}
