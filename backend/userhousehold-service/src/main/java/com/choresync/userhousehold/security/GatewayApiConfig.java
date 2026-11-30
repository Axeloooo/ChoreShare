package com.choresync.userhousehold.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class GatewayApiConfig implements WebMvcConfigurer {

  private final GatewayTokenInterceptor gatewayTokenInterceptor;

  public GatewayApiConfig(GatewayTokenInterceptor gatewayTokenInterceptor) {
    this.gatewayTokenInterceptor = gatewayTokenInterceptor;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(gatewayTokenInterceptor).addPathPatterns("/api/**");
  }
}
