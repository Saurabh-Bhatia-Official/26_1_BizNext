package com.biznext.erp.settings;

import com.biznext.erp.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SettingsService {
    private final BusinessSettingRepository repository;
    private final JdbcTemplate jdbc;

    public SettingsService(BusinessSettingRepository repository, JdbcTemplate jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    public Map<String, String> get(Long businessId) {
        Map<String, String> values = new LinkedHashMap<>();
        repository.findByBusinessId(businessId).forEach(item -> values.put(item.getKey(), item.getValue()));
        return values;
    }

    @Transactional
    public Map<String, String> update(Long businessId, Map<String, String> settings) {
        Integer businessCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM businesses WHERE id = ?", Integer.class, businessId);
        if (businessCount == null || businessCount == 0) {
            throw new ApiException("Business not found.", HttpStatus.NOT_FOUND);
        }
        if (settings == null || settings.isEmpty()) {
            throw new ApiException("At least one setting entry is required.", HttpStatus.BAD_REQUEST);
        }

        for (Map.Entry<String, String> entry : settings.entrySet()) {
            String keyName = entry.getKey();
            if (keyName == null || keyName.isBlank()) {
                throw new ApiException("Setting key must not be blank.", HttpStatus.BAD_REQUEST);
            }
            String trimmedKey = keyName.trim();
            if (trimmedKey.length() > 128) {
                throw new ApiException("Setting key '" + trimmedKey + "' must not exceed 128 characters.",
                        HttpStatus.BAD_REQUEST);
            }
            if (entry.getValue() == null) {
                throw new ApiException("Setting value for '" + trimmedKey + "' must not be null.",
                        HttpStatus.BAD_REQUEST);
            }

            BusinessSettingEntity.Key key = new BusinessSettingEntity.Key(businessId, trimmedKey);
            BusinessSettingEntity entity = repository.findById(key).orElseGet(BusinessSettingEntity::new);
            entity.setBusinessId(businessId);
            entity.setKey(trimmedKey);
            entity.setValue(entry.getValue());
            repository.save(entity);
        }
        return get(businessId);
    }
}
