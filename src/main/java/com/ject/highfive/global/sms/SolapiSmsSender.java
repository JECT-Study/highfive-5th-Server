package com.ject.highfive.global.sms;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// 솔라피 문자 발송 (JECT-113). 공식 Java SDK(com.solapi:sdk)와 같은 주소·인증 방식으로 직접 부른다.
// HTTP 200이어도 failedMessageList에 들어 있으면 보내지 못한 것이다 (예: 1062 발신번호 미등록)
@Slf4j
public class SolapiSmsSender implements SmsSender {

  private static final String SEND_PATH = "/messages/v4/send-many/fast";
  private static final String HMAC = "HmacSHA256";

  private final SmsProperties properties;
  private final RestClient restClient;
  private final Clock clock;

  // baseUrl·타임아웃은 builder에 미리 넣어 준다 (테스트에서는 가짜 서버를 묶은 builder를 넘긴다)
  public SolapiSmsSender(SmsProperties properties, RestClient.Builder builder, Clock clock) {
    this.properties = properties;
    this.restClient = builder.build();
    this.clock = clock;
  }

  @Override
  public void send(String phone, String message) {
    SendRequest request =
        new SendRequest(List.of(new Message(phone, properties.senderDigits(), message)));
    SendResponse response;
    try {
      response =
          restClient
              .post()
              .uri(SEND_PATH)
              .header(HttpHeaders.AUTHORIZATION, authorization())
              .contentType(MediaType.APPLICATION_JSON)
              .body(request)
              .retrieve()
              .body(SendResponse.class);
    } catch (RestClientException e) {
      // 메시지 내용(인증번호)은 남기지 않는다
      log.warn("[SMS 실패] to=***{} reason={}", last4(phone), e.getMessage());
      throw new SmsSendException("솔라피 요청 실패", e);
    }

    if (response != null
        && response.failedMessageList() != null
        && !response.failedMessageList().isEmpty()) {
      FailedMessage failed = response.failedMessageList().get(0);
      log.warn(
          "[SMS 실패] to=***{} statusCode={} statusMessage={}",
          last4(phone),
          failed.statusCode(),
          failed.statusMessage());
      throw new SmsSendException("솔라피 접수 실패: " + failed.statusCode());
    }
    log.info("[SMS 발송] to=***{}", last4(phone));
  }

  // HMAC-SHA256 Apikey=..., Date=..., salt=..., signature=hex(HmacSHA256(시크릿, Date + salt))
  String authorization() {
    String date = Instant.now(clock).toString();
    String salt = UUID.randomUUID().toString().replace("-", "");
    return "HMAC-SHA256 Apikey="
        + properties.apiKey().strip()
        + ", Date="
        + date
        + ", salt="
        + salt
        + ", signature="
        + sign(date + salt);
  }

  private String sign(String value) {
    try {
      Mac mac = Mac.getInstance(HMAC);
      mac.init(
          new SecretKeySpec(properties.apiSecret().strip().getBytes(StandardCharsets.UTF_8), HMAC));
      return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("솔라피 서명을 만들지 못했습니다.", e);
    }
  }

  private static String last4(String phone) {
    return phone.substring(phone.length() - 4);
  }

  record SendRequest(List<Message> messages) {}

  record Message(String to, String from, String text) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record SendResponse(List<FailedMessage> failedMessageList) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record FailedMessage(String statusCode, String statusMessage) {}
}
