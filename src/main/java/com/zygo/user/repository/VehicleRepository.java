package com.zygo.user.repository;

import com.zygo.user.domain.VehicleEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface VehicleRepository extends JpaRepository<VehicleEntity, UUID> {
    List<VehicleEntity> findByUserId(UUID userId);
}
