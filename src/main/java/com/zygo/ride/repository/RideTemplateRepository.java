package com.zygo.ride.repository;

import com.zygo.ride.domain.RideTemplateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface RideTemplateRepository extends JpaRepository<RideTemplateEntity, UUID> {
    List<RideTemplateEntity> findByHostId(UUID hostId);
    List<RideTemplateEntity> findByActiveTrue();
}
