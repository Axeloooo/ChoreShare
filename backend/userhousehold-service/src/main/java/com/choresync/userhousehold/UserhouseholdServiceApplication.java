package com.choresync.userhousehold;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

import com.choresync.userhousehold.security.Headers;

@SpringBootApplication
@EnableDiscoveryClient
public class UserhouseholdServiceApplication {
	public static void main(String[] args) {
		SpringApplication.run(UserhouseholdServiceApplication.class, args);
	}

	@Bean
	@LoadBalanced
	public RestTemplate restTemplate(@Value("${internal.token:}") String internalToken) {
		RestTemplate restTemplate = new RestTemplate();
		restTemplate.getInterceptors().add((request, body, execution) -> {
			request.getHeaders().set(Headers.INTERNAL_TOKEN, internalToken);
			return execution.execute(request, body);
		});
		return restTemplate;
	}
}
