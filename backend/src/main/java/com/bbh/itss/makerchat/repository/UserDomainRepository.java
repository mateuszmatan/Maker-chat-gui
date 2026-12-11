package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.user.domain.UserDomain;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserDomainRepository extends JpaRepository<UserDomain, Long> {
    List<UserDomain> findAllByUserId(Long userId);
}
