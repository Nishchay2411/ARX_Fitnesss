package com.arxfitness.gym.model.converter;

import com.arxfitness.gym.model.Membership.MembershipStatus;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class MembershipStatusConverter implements AttributeConverter<MembershipStatus, String> {

    @Override
    public String convertToDatabaseColumn(MembershipStatus attribute) {
        if (attribute == null) return null;
        return attribute.toString();
    }

    @Override
    public MembershipStatus convertToEntityAttribute(String dbData) {
        if (dbData == null) return null;
        for (MembershipStatus s : MembershipStatus.values()) {
            if (s.toString().equals(dbData) || s.name().equals(dbData)) {
                return s;
            }
        }
        throw new IllegalArgumentException("Unknown membership status: " + dbData);
    }
}
