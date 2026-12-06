package com.ject.highfive.booking.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ject.highfive.booking.service.BookingService;
import com.ject.highfive.booking.service.MyTicketService;
import com.ject.highfive.booking.service.PublicTicketPageService;
import com.ject.highfive.global.exception.BusinessException;
import com.ject.highfive.support.WebMvcSecurityConfig;
import com.ject.highfive.ticket.exception.TicketErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = PublicBookingController.class)
@Import(WebMvcSecurityConfig.class)
class PublicBookingControllerTest {

  private static final String URL = "/api/v1/public/ticket-pages/{slug}";

  @Autowired MockMvc mockMvc;
  @MockitoBean PublicTicketPageService publicTicketPageService;
  @MockitoBean BookingService bookingService;
  @MockitoBean MyTicketService myTicketService;

  @Test
  @DisplayName("로그인 없이 공연 페이지를 조회할 수 있다")
  void getsPageWithoutLogin() throws Exception {
    mockMvc.perform(get(URL, "abc")).andExpect(status().isOk());
  }

  @Test
  @DisplayName("없는 링크면 404 TICKET_001")
  void returns404ForUnknownSlug() throws Exception {
    given(publicTicketPageService.get("abc"))
        .willThrow(new BusinessException(TicketErrorCode.TICKET_PAGE_NOT_FOUND));

    mockMvc
        .perform(get(URL, "abc"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("TICKET_001"));
  }

  @Test
  @DisplayName("로그인 없이 내 티켓을 조회할 수 있다")
  void getsMyTicketWithoutLogin() throws Exception {
    mockMvc
        .perform(
            post(URL + "/my-ticket", "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"010-1234-5678\",\"password\":\"1234\"}"))
        .andExpect(status().isOk());
  }

  @Test
  @DisplayName("번호 형식이 틀리면 400")
  void rejectsInvalidPhone() throws Exception {
    mockMvc
        .perform(
            post(URL + "/my-ticket", "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"12345\",\"password\":\"1234\"}"))
        .andExpect(status().isBadRequest());
  }

  @Test
  @DisplayName("로그인 없이 내 티켓을 취소할 수 있다")
  void cancelsMyTicketWithoutLogin() throws Exception {
    mockMvc
        .perform(
            post(URL + "/my-ticket/cancel", "abc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"010-1234-5678\",\"password\":\"1234\"}"))
        .andExpect(status().isOk());
  }
}
