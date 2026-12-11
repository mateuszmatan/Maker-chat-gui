package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.user.UserRoleConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RoleConfigRepository extends JpaRepository<UserRoleConfig, Long> {
    List<UserRoleConfig> findByUserRoleFromAdminLiteIn(List<String> roles);
}
