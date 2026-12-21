package com.ject.highfive.user.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(WithdrawalProperties.class)
public class WithdrawalConfig {}
