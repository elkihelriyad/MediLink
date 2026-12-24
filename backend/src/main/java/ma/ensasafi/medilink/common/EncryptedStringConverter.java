package ma.ensasafi.medilink.common;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return CryptoService.encryptStatic(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return CryptoService.decryptStatic(dbData);
    }
}
