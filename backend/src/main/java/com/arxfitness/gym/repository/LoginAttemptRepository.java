package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.LoginAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

public interface LoginAttemptRepository extends JpaRepository<LoginAttempt, Long> {

    @Query("SELECT l FROM LoginAttempt l WHERE LOWER(l.email) = LOWER(:email) AND l.attemptedAt >= :since ORDER BY l.attemptedAt DESC, l.id DESC")
    List<LoginAttempt> findRecentAttempts(@Param("email") String email, @Param("since") LocalDateTime since);
}
