package com.arxfitness.gym.repository;

import com.arxfitness.gym.model.ApplicationSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ApplicationSettingRepository extends JpaRepository<ApplicationSetting, Long> {
    Optional<ApplicationSetting> findBySettingKey(String key);
}

