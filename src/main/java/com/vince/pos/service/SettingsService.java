package com.vince.pos.service;

import com.vince.pos.settings.Settings;
import com.vince.pos.settings.SettingsRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SettingsService {

    private final SettingsRepository settingsRepository;

    public SettingsService(SettingsRepository settingsRepository) {
        this.settingsRepository = settingsRepository;
    }

    public List<Settings> getAll() {
        return settingsRepository.findAll();
    }

    public Settings getById(Long id) {
        return settingsRepository.findById(id).orElseThrow();
    }

    public Settings create(Settings settings) {
        return settingsRepository.save(settings);
    }

    public Settings update(Long id, Settings updated) {
        Settings existing = getById(id);
        existing.setShopName(updated.getShopName());
        existing.setTaxPercentage(updated.getTaxPercentage());
        existing.setLowStockDefaultThreshold(updated.getLowStockDefaultThreshold());
        existing.setReceiptFooter(updated.getReceiptFooter());
        existing.setReorderBufferDays(updated.getReorderBufferDays());
        existing.setCurrencySymbol(updated.getCurrencySymbol());
        return settingsRepository.save(existing);
    }

    public void delete(Long id) {
        settingsRepository.deleteById(id);
    }
}