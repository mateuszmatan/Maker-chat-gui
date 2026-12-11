package com.bbh.itss.makerchat.entity.config;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;


@Entity
@Table(name = "DIM_CONFIGURATION")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class ActiveConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CONFIG_ID", nullable = false)
    private Long configId;

    @Column(name = "DATA_SUBDOMAIN", nullable = false)
    private String dataSubdomain;

    @Column(name = "CONFIG_VERSION", nullable = false)
    private String configVersion;

    @CreationTimestamp
    @Column(name = "CREATED_TIMESTAMP")
    private LocalDateTime createdTimestamp;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @UpdateTimestamp
    @Column(name = "UPDATED_TIMESTAMP")
    private LocalDateTime updatedTimestamp;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Lob
    @Column(name = "JSON_TERM_FILE", columnDefinition = "CLOB")
    private String jsonTermFile;

}

