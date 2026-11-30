package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.Admin;
import com.arxfitness.gym.model.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByToken(String token);
    List<PasswordResetToken> findByAdminAndUsedFalse(Admin admin);
}
