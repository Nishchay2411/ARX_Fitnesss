package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.Membership;
import com.arxfitness.gym.model.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MembershipRepository extends JpaRepository<Membership, Long> {

    @Query("SELECT m FROM Membership m JOIN FETCH m.member WHERE m.member = :member ORDER BY m.createdAt DESC, m.id DESC")
    List<Membership> findByMemberOrderByCreatedAtDesc(@Param("member") Member member);

    Optional<Membership> findTopByMemberOrderByIdDesc(Member member);

    default Optional<Membership> findTopByMemberOrderByCreatedAtDesc(Member member) {
        return findTopByMemberOrderByIdDesc(member);
    }

    @Query("SELECT m FROM Membership m JOIN FETCH m.member WHERE m.id IN " +
           "(SELECT MAX(m2.id) FROM Membership m2 GROUP BY m2.member.id) " +
           "AND m.status = :status ORDER BY m.expiryDate ASC")
    List<Membership> findLatestByStatus(@Param("status") Membership.MembershipStatus status);

    @Query("SELECT m FROM Membership m JOIN FETCH m.member WHERE m.id IN " +
           "(SELECT MAX(m2.id) FROM Membership m2 GROUP BY m2.member.id) " +
           "AND m.status IN :statuses AND m.expiryDate BETWEEN :start AND :end ORDER BY m.expiryDate ASC")
    List<Membership> findLatestExpiringSoon(
        @Param("statuses") List<Membership.MembershipStatus> statuses,
        @Param("start") LocalDate start,
        @Param("end") LocalDate end
    );

    @Query("SELECT COUNT(m) FROM Membership m WHERE m.id IN " +
           "(SELECT MAX(m2.id) FROM Membership m2 GROUP BY m2.member.id) " +
           "AND m.status = :status")
    long countLatestByStatus(@Param("status") Membership.MembershipStatus status);

    @Query("SELECT m FROM Membership m JOIN FETCH m.member WHERE m.id IN " +
           "(SELECT MAX(m2.id) FROM Membership m2 GROUP BY m2.member.id) " +
           "AND m.status IN :statuses ORDER BY m.expiryDate ASC")
    List<Membership> findLatestByStatuses(@Param("statuses") List<Membership.MembershipStatus> statuses);

    @Query("SELECT m FROM Membership m JOIN FETCH m.member WHERE m.id IN " +
           "(SELECT MAX(m2.id) FROM Membership m2 GROUP BY m2.member.id) " +
           "AND m.status = :status ORDER BY m.cancelledAt DESC")
    List<Membership> findLatestCancelled(@Param("status") Membership.MembershipStatus status);

    @Query("SELECT COUNT(m) FROM Membership m WHERE m.plan.id = :planId AND m.status IN :statuses " +
           "AND m.id IN (SELECT MAX(m2.id) FROM Membership m2 GROUP BY m2.member.id)")
    long countByPlanIdAndStatusIn(@Param("planId") Long planId, @Param("statuses") List<Membership.MembershipStatus> statuses);

    List<Membership> findByPlanId(Long planId);
}
