package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("SELECT n FROM Notification n LEFT JOIN FETCH n.member ORDER BY n.createdAt DESC, n.id DESC")
    List<Notification> findAllOrderByCreatedAtDesc();

    long countByReadFalse();

    List<Notification> findByReadFalseOrderByCreatedAtDesc();

    boolean existsByTypeAndMemberIdAndCreatedAtAfter(String type, Long memberId, LocalDateTime after);

    @Modifying
    @Query("UPDATE Notification n SET n.member = NULL WHERE n.member.id = :memberId")
    void clearMemberReference(@Param("memberId") Long memberId);
}
