package com.bbh.itss.makerchat.entity.user;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "DIM_USER_DOMAIN_MAPPING")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class DremioUserRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "MAP_ID", nullable = false)
    private Long mapId;

    @Column(name = "APPLICATION_NAME")
    private String applicationName;

    @Column(name = "DREMIO_USER_ROLE")
    private String dremioUserRole;

    @CreationTimestamp
    @Column(name = "CREATED_TIMESTAMP", nullable = false)
    private LocalDateTime createdTimestamp;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @UpdateTimestamp
    @Column(name = "UPDATED_TIMESTAMP")
    private LocalDateTime updatedTimestamp;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

}

