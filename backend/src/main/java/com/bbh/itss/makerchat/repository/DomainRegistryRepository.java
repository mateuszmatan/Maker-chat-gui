package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.user.domain.DomainRegistry;
import com.bbh.itss.makerchat.entity.user.domain.UserDomain;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DomainRegistryRepository extends JpaRepository<DomainRegistry, Long> {
    DomainRegistry findByDomainId(Long domainId);

    List<DomainRegistry> findAllByOrderByDomainIdAsc();

    List<DomainRegistry> findByDisabledTimestampIsNullOrderByDomainIdAsc();

    boolean existsByDomainDisplayNameIgnoreCase(String domainDisplayName);

    boolean existsByDomainDisplayNameIgnoreCaseAndDomainIdNot(String domainDisplayName, Long domainId);
}
