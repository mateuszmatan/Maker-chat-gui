package com.bbh.itss.makerchat.entity.user.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Entity
@Table(name = "DIM_DOMAIN_REGISTRY")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
public class DomainRegistry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "DOMAIN_ID", nullable = false)
    private Long domainId;

    @Column(name = "DOMAIN_DISPLAY_NAME")
    private String domainDisplayName;

    @Column(name = "ACTIVE_CONFIG_VERSION")
    private Long activeConfigVersion;

    @Column(name = "CREATED_TIMESTAMP")
    private LocalDateTime createdTimestamp;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "UPDATED_TIMESTAMP")
    private LocalDateTime updatedTimestamp;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "DISABLED_TIMESTAMP")
    private LocalDateTime disabledTimestamp;

    public boolean isEnabled() {
        return disabledTimestamp == null;
    }

}
