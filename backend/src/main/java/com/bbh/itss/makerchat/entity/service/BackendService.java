package com.bbh.itss.makerchat.entity.service;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

@Entity
@Table(name = "DIM_BACKEND_SERVICE")
@Getter
@Setter
@NoArgsConstructor
@Accessors(chain = true)
public class BackendService {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "SERVICE_ID", nullable = false)
    private Long serviceId;

    @Column(name = "SERVICE_NAME", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "SERVICE_TYPE", nullable = false, length = 20)
    private BackendServiceType type;

    @Column(name = "DOMAIN_ID", nullable = false)
    private Long domainId;

    @Column(name = "ENDPOINT_URL", nullable = false, length = 500)
    private String endpointUrl;

    @Column(name = "HEALTH_URL", nullable = false, length = 500)
    private String healthUrl;

    @Column(name = "SERVICE_PORT", nullable = false)
    private Integer port;

    @Column(name = "CREATED_TIMESTAMP", nullable = false)
    private LocalDateTime createdTimestamp;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "UPDATED_TIMESTAMP")
    private LocalDateTime updatedTimestamp;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    public String endpoint() {
        return ServiceAddress.withPort(endpointUrl, port);
    }

    public String health() {
        return ServiceAddress.health(endpointUrl, healthUrl, port);
    }

    public String origin() {
        return ServiceAddress.origin(endpointUrl, port);
    }
}
