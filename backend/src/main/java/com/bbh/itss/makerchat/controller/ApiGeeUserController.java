package com.bbh.itss.makerchat.controller;

import com.azure.core.annotation.QueryParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.reactive.function.client.WebClient;

@Slf4j
@RestController
@RequestMapping("/api/apigee/user")
public class ApiGeeUserController {

    private final RestTemplate oAuth2RestTemplate;

    @Value("${apigee.client.url}")
    private String url;

    public ApiGeeUserController(@Qualifier("oAuth2RestTemplate") RestTemplate restTemplate) {
        this.oAuth2RestTemplate = restTemplate;
    }


    @GetMapping("/permissions")
    public String getUserPermissions(
            @QueryParam("productId") String productId,
            @QueryParam("userId") String userId
    ) {
        return oAuth2RestTemplate.getForObject(
                url + "/v1/products/" + productId + "/user-permissions/" + userId,
                String.class
        );
    }

    @GetMapping("/products")
    public String getUserProducts(
            @QueryParam("userId") String userId
    ) {
        return oAuth2RestTemplate.getForObject(
                url + "/v1/products/userId=" + userId,
                String.class
        );
    }

}