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
@Table(name = "DIM_ROLE_PERMISSION_CONFIG_LOOKUP")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class UserRoleConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "LOOKUP_ID", nullable = false)
    private Long lookupId;

    @Column(name = "USER_ROLE_FROM_ADMINLITE")
    private String userRoleFromAdminLite;

    @Column(name = "CONFIG_ID")
    private Long configId;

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

