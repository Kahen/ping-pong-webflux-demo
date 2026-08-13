package com.kahen.pingpong.audit

import spock.lang.Specification

class AuditApplicationSpec extends Specification {

    def "application type is loadable"() {
        expect:
        AuditApplication.name.endsWith("AuditApplication")
    }
}
