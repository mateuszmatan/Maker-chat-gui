package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.config.Config;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConfigRepository extends JpaRepository<Config, Long> {
    Optional<Config> findByDomainIdAndConfigVersion(Long domainId, Long configVersion);

    List<Config> findByDomainIdOrderByConfigVersionDesc(Long domainId);

    boolean existsByDomainId(Long domainId);

    @Query("select c.domainId as domainId, count(c) as versions from Config c where c.domainId is not null group by c.domainId")
    List<DomainVersions> countVersionsPerDomain();

    interface DomainVersions {
        Long getDomainId();

        Long getVersions();
    }
}

