package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.user.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserProfile, Long> {
    Optional<UserProfile> findByUserName(String username);

    Optional<UserProfile> findByUserLanId(String lanId);
}
