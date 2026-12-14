package com.ject.highfive.global.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 티켓 페이지 계좌번호 암호화 키. openssl rand -base64 32
@ConfigurationProperties("account.crypto")
public record AccountCryptoProperties(String key) {}
