package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.DatabaseBackup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DatabaseBackupRepository extends JpaRepository<DatabaseBackup, Long> {
    List<DatabaseBackup> findAllByOrderByCreatedAtDesc();
    long countByStatus(DatabaseBackup.BackupStatus status);
}

