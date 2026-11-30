package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface MemberRepository extends JpaRepository<Member, Long> {
    List<Member> findByFullNameContainingIgnoreCaseOrderByCreatedAtDesc(String name);

    @Query("SELECT COUNT(m) FROM Member m")
    long countAllMembers();
}

