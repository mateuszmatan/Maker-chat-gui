package com.bbh.itss.makerchat.controller

import org.springframework.web.client.RestTemplate
import spock.lang.Specification

class ApiGeeUserControllerSpec extends Specification {

    def gateway = Mock(RestTemplate)
    def controller = new ApiGeeUserController(gateway)

    def setup() {
        controller.url = "http://gateway"
    }

    def "the permissions of a user for a product are read from the gateway"() {
        when:
        def answer = controller.getUserPermissions("CHAT", "A100001")

        then:
        1 * gateway.getForObject("http://gateway/v1/products/CHAT/user-permissions/A100001", String, *_) >> '["read"]'
        answer == '["read"]'
    }

    def "the products of a user are read from the gateway"() {
        when:
        def answer = controller.getUserProducts("A100001")

        then:
        1 * gateway.getForObject("http://gateway/v1/products/userId=A100001", String, *_) >> '["CHAT"]'
        answer == '["CHAT"]'
    }
}
