package com.bbh.itss.makerchat.repository;

import com.bbh.itss.makerchat.entity.service.BackendService;
import com.bbh.itss.makerchat.entity.service.BackendServiceType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BackendServiceRepository extends JpaRepository<BackendService, Long> {

    List<BackendService> findAllByOrderByDomainIdAscServiceIdAsc();

    List<BackendService> findByDomainIdOrderByServiceIdAsc(Long domainId);

    List<BackendService> findByDomainIdAndTypeOrderByServiceIdAsc(Long domainId, BackendServiceType type);

    List<BackendService> findByTypeOrderByServiceIdAsc(BackendServiceType type);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndServiceIdNot(String name, Long serviceId);
}
