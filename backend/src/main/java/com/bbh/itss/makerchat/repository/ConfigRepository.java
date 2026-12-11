package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.config.Config;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConfigRepository extends JpaRepository<Config, Long> {
    Optional<Config> findByDomainIdAndConfigVersion(Long domainId, Long configVersion);

    List<Config> findByDomainIdOrderByConfigVersionDesc(Long domainId);
}

