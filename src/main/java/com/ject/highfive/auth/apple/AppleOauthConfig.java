package com.ject.highfive.auth.apple;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AppleOauthProperties.class)
public class AppleOauthConfig {}
