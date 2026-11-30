package com.arxfitness.gym.model.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import com.arxfitness.gym.model.Payment.PaymentType;

@Converter
public class PaymentTypeConverter
        implements AttributeConverter<PaymentType, String> {

    @Override
    public String convertToDatabaseColumn(PaymentType paymentType) {

        if (paymentType == null) {
            return null;
        }

        return paymentType.toString();
    }

    @Override
    public PaymentType convertToEntityAttribute(String dbData) {

        if (dbData == null) {
            return null;
        }

        return switch (dbData) {
            case "New Membership" -> PaymentType.New_Membership;
            case "Renewal" -> PaymentType.Renewal;

            default -> throw new IllegalArgumentException(
                    "Unknown payment type: " + dbData);
        };
    }
}