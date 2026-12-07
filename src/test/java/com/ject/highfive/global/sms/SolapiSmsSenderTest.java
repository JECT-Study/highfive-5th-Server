package com.ject.highfive.global.sms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.ject.highfive.support.TestClock;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SolapiSmsSenderTest {

  private static final SmsProperties PROPERTIES =
      new SmsProperties("test-key", "test-secret", "010-0000-0000", "https://api.solapi.com");
  private static final String SEND_URL = "https://api.solapi.com/messages/v4/send-many/fast";

  private MockRestServiceServer server;
  private SolapiSmsSender sender;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl(PROPERTIES.baseUrlOrDefault());
    server = MockRestServiceServer.bindTo(builder).build();
    sender = new SolapiSmsSender(PROPERTIES, builder, TestClock.fixed());
  }

  @Test
  @DisplayName("수신번호·발신번호(숫자만)·내용을 담아 솔라피로 보낸다")
  void sendsMessage() {
    server
        .expect(requestTo(SEND_URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header(HttpHeaders.AUTHORIZATION, startsWith("HMAC-SHA256 Apikey=test-key, ")))
        .andExpect(jsonPath("$.messages[0].to").value("01012345678"))
        .andExpect(jsonPath("$.messages[0].from").value("01000000000"))
        .andExpect(jsonPath("$.messages[0].text").value("인증번호 123456"))
        .andRespond(
            withSuccess("{\"failedMessageList\":[],\"groupInfo\":{}}", MediaType.APPLICATION_JSON));

    sender.send("01012345678", "인증번호 123456");

    server.verify();
  }

  @Test
  @DisplayName("서명은 시크릿으로 Date + salt를 HmacSHA256 한 16진수 값이다")
  void signsWithSecret() throws Exception {
    Map<String, String> fields = new LinkedHashMap<>();
    for (String part : sender.authorization().substring("HMAC-SHA256 ".length()).split(", ")) {
      String[] keyValue = part.split("=", 2);
      fields.put(keyValue[0], keyValue[1]);
    }

    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec("test-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    String expected =
        HexFormat.of()
            .formatHex(
                mac.doFinal(
                    (fields.get("Date") + fields.get("salt")).getBytes(StandardCharsets.UTF_8)));

    assertThat(fields.get("Apikey")).isEqualTo("test-key");
    assertThat(fields.get("signature")).isEqualTo(expected);
  }

  @Test
  @DisplayName("HTTP 200이어도 실패 목록에 있으면 보내지 못한 것이다 (발신번호 미등록 등)")
  void failsWhenMessageRejected() {
    server
        .expect(requestTo(SEND_URL))
        .andRespond(
            withSuccess(
                "{\"failedMessageList\":[{\"statusCode\":\"1062\","
                    + "\"statusMessage\":\"발신번호 미등록\"}]}",
                MediaType.APPLICATION_JSON));

    assertThatThrownBy(() -> sender.send("01012345678", "인증번호 123456"))
        .isInstanceOf(SmsSendException.class);
  }

  @Test
  @DisplayName("솔라피 서버 오류면 보내지 못한 것이다")
  void failsOnServerError() {
    server.expect(requestTo(SEND_URL)).andRespond(withServerError());

    assertThatThrownBy(() -> sender.send("01012345678", "인증번호 123456"))
        .isInstanceOf(SmsSendException.class);
  }
}
