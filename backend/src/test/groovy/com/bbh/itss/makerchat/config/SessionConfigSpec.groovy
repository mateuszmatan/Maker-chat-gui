package com.bbh.itss.makerchat.config

import org.springframework.boot.web.server.Cookie
import org.springframework.boot.web.servlet.server.CookieSameSiteSupplier
import spock.lang.Specification

class SessionConfigSpec extends Specification {

    def sessionConfig = new SessionConfig()

    def "cookie sameSite should be set to strict"() {
        when:
        CookieSameSiteSupplier supplier = sessionConfig.cookieSameSiteSupplier()

        then:
        supplier != null

        and:
        supplier.properties.get("arg\$1") == Cookie.SameSite.STRICT

    }
}
