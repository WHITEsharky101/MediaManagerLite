package ru.whitesharky.mediamanagerlite.service.settings;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.whitesharky.mediamanagerlite.adapter.dto.SettingsDto;
import ru.whitesharky.mediamanagerlite.adapter.hibernate.CategoryRepo;
import ru.whitesharky.mediamanagerlite.adapter.hibernate.DubRepo;
import ru.whitesharky.mediamanagerlite.adapter.hibernate.SettingsRepo;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.Dub;

import java.nio.file.Path;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class SettingsServiceImpl implements SettingsService {
    private final SettingsRepo settingsRepository;
    private final CategoryRepo categoryRepo;
    private final DubRepo dubRepo;
    private UserSettings currentUserSettings;

    @Override
    public UserSettings findCurrentSettings() {
        if (currentUserSettings == null) {
            currentUserSettings = settingsRepository.findById(1L).orElse(new UserSettings());
        }
        return currentUserSettings;
    }

    @Override
    public void saveSettings(SettingsDto settingsDto) {
        UserSettings userSettings = findCurrentSettings();
        Set<String> set = new HashSet<>();
        set.add(Path.of(settingsDto.getLibPath()).toString());
        userSettings.setLibPath(set);
        userSettings.setHost(settingsDto.getHost());
        userSettings.setPort(settingsDto.getPort());
        userSettings.setLogin(settingsDto.getLogin());
        if (!userSettings.getHashPassword().equals(settingsDto.getPassword())) userSettings
                .setHashPassword(Base64.getEncoder().encodeToString(settingsDto.getPassword().getBytes()));
        userSettings.setTorrentsPath(settingsDto.getTorrentsPath());
        userSettings.setFfmpegPath(settingsDto.getFfmpegPath());
        settingsRepository.save(userSettings);
        currentUserSettings = userSettings;
    }

    @Override
    public List<Category> getCategories() {
        return categoryRepo.findAll();
    }

    @Override
    public List<Dub> findAllDubs() {
        return dubRepo.findAll();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Dub findOrCreateDubByName(String name) {
        Dub dub = dubRepo.findByNameIgnoreCase(name.trim()).orElse(new Dub(name.trim()));
        if (dub.getId()==null) {
            try {
                saveDub(dub);
            } catch (DataIntegrityViolationException ex) {
                log.warn("Dub {} already exist, trying to find", dub.getName(), ex);
                return findOrCreateDubByName(dub.getName());
            } catch (Exception ex) {
                log.error("Can't save dub {}", dub.getName(), ex);
            }
        }
        return dub;
    }

    @Override
    public void saveDubs(List<Dub> dubs) {
        for (Dub dub : dubs) {
            saveDub(dub);
        }
    }

    @Override
    public void saveDub(Dub dub) {
        dubRepo.saveAndFlush(dub);
    }

    @Override
    public void deleteDub(int dubId) {
        dubRepo.deleteById((long)dubId);
    }

    @Override
    public void saveCategories(List<Category> categories) {
        for (Category category : categories) {
            categoryRepo.save(category);
        }
    }

    @Override
    public void deleteCategory(int categoryId) {
        categoryRepo.deleteById((long)categoryId);
    }
}
