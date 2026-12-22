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
        /*
         * This is the identity creation step after successful OTP verification.
         * Existing users are found by their unique phone. A new user receives a
         * random UUID and the verified phone. Controllers then authorize actions
         * using this UUID rather than trusting a phone in a request body.
         *
         * The phone is unique in PostgreSQL, so concurrent authentication may
         * still rely on the database unique constraint for consistency.
         */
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
