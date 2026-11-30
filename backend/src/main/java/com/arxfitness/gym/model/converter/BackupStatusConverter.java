package com.arxfitness.gym.model.converter;

import com.arxfitness.gym.model.DatabaseBackup.BackupStatus;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class BackupStatusConverter implements AttributeConverter<BackupStatus, String> {

    @Override
    public String convertToDatabaseColumn(BackupStatus attribute) {
        if (attribute == null) return null;
        return attribute.toString();
    }

    @Override
    public BackupStatus convertToEntityAttribute(String dbData) {
        if (dbData == null) return null;
        for (BackupStatus s : BackupStatus.values()) {
            if (s.toString().equals(dbData) || s.name().equals(dbData)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Unknown backup status: " + dbData);
    }
}
