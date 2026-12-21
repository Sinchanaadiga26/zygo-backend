package com.zygo.user.web;

import com.zygo.shared.security.CurrentUser;
import com.zygo.shared.web.ApiResponse;
import com.zygo.user.api.UserSummaryDto;
import com.zygo.user.domain.UserEntity;
import com.zygo.user.domain.VehicleEntity;
import com.zygo.user.repository.UserRepository;
import com.zygo.user.repository.VehicleRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserRepository userRepo;
    private final VehicleRepository vehicleRepo;

    public UserController(UserRepository userRepo, VehicleRepository vehicleRepo) {
        this.userRepo = userRepo;
        this.vehicleRepo = vehicleRepo;
    }

    @GetMapping("/me")
    public ApiResponse<UserSummaryDto> me(@AuthenticationPrincipal CurrentUser current) {
        UserEntity u = userRepo.findById(current.userId()).orElseGet(() -> {
            UserEntity created = new UserEntity();
            created.setId(current.userId());
            created.setPhone(current.phone());
            return userRepo.save(created);
        });
        return ApiResponse.ok(new UserSummaryDto(
                u.getId(), u.getFullName(), u.getGender(), u.isCorpVerified(),
                u.getCorpEmail(), u.getTrustScore(), u.getRatingAvg()
        ));
    }

    public record UpdateProfileReq(String fullName, String gender, String emergencyContactPhone) {}

    @PatchMapping("/me")
    public ApiResponse<UserSummaryDto> update(@AuthenticationPrincipal CurrentUser current, @RequestBody UpdateProfileReq req) {
        UserEntity u = userRepo.findById(current.userId()).orElseThrow();
        if (req.fullName() != null) u.setFullName(req.fullName());
        if (req.gender() != null) u.setGender(req.gender());
        if (req.emergencyContactPhone() != null) u.setEmergencyContactPhone(req.emergencyContactPhone());
        u.setUpdatedAt(Instant.now());
        userRepo.save(u);
        return me(current);
    }

    public record CorpVerifyReq(String corpEmail) {}

    @PostMapping("/me/corp-email/verify")
    public ApiResponse<UserSummaryDto> verifyCorp(@AuthenticationPrincipal CurrentUser current, @RequestBody CorpVerifyReq req) {
        UserEntity u = userRepo.findById(current.userId()).orElseThrow();
        u.setCorpEmail(req.corpEmail());
        u.setCorpVerified(req.corpEmail() != null && req.corpEmail().contains("@"));
        userRepo.save(u);
        return me(current);
    }

    public record VehicleReq(String vehicleType, String plateNumber, String model, String color, int seatCapacity) {}

    @PostMapping("/me/vehicles")
    public ApiResponse<VehicleEntity> addVehicle(@AuthenticationPrincipal CurrentUser current, @RequestBody VehicleReq req) {
        VehicleEntity v = new VehicleEntity();
        v.setId(UUID.randomUUID());
        v.setUserId(current.userId());
        v.setVehicleType(req.vehicleType());
        v.setPlateNumber(req.plateNumber());
        v.setModel(req.model());
        v.setColor(req.color());
        v.setSeatCapacity(req.seatCapacity());
        v.setRcVerified(true);
        return ApiResponse.ok(vehicleRepo.save(v));
    }

    @GetMapping("/me/vehicles")
    public ApiResponse<List<VehicleEntity>> listVehicles(@AuthenticationPrincipal CurrentUser current) {
        return ApiResponse.ok(vehicleRepo.findByUserId(current.userId()));
    }
}
