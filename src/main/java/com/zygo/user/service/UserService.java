package com.zygo.user.service;

import com.zygo.shared.exception.ResourceNotFoundException;
import com.zygo.user.api.UserFacade;
import com.zygo.user.api.UserSummaryDto;
import com.zygo.user.domain.UserEntity;
import com.zygo.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class UserService implements UserFacade {
    private final UserRepository userRepo;

    public UserService(UserRepository userRepo) {
        this.userRepo = userRepo;
    }

    @Override
    @Transactional
    public UUID findOrCreateUserByPhone(String phone) {
        return userRepo.findByPhone(phone)
                .map(UserEntity::getId)
                .orElseGet(() -> {
                    UserEntity u = new UserEntity();
                    u.setId(UUID.randomUUID());
                    u.setPhone(phone);
                    return userRepo.save(u).getId();
                });
    }

    @Override
    public String getPhoneByUserId(UUID userId) {
        return userRepo.findById(userId)
                .map(UserEntity::getPhone)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Override
    public UserSummaryDto getUserSummary(UUID userId) {
        UserEntity u = userRepo.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return new UserSummaryDto(u.getId(), u.getFullName(), u.getGender(),
                u.isCorpVerified(), u.getCorpEmail(), u.getTrustScore(), u.getRatingAvg());
    }

    @Override
    @Transactional
    public void adjustTrustScore(UUID userId, int delta) {
        userRepo.findById(userId).ifPresent(u -> {
            u.setTrustScore(Math.max(0, Math.min(100, u.getTrustScore() + delta)));
            u.setUpdatedAt(Instant.now());
            userRepo.save(u);
        });
    }
}
