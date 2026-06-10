package ru.whitesharky.mediamanagerlite.service.settings;

import ru.whitesharky.mediamanagerlite.adapter.dto.SettingsDto;
import ru.whitesharky.mediamanagerlite.domain.UserSettings;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.Dub;

import java.util.List;

public interface SettingsService {
    UserSettings findCurrentSettings();
    void saveSettings(SettingsDto settingsDto);
    List<Category> getCategories();
    List<Dub> findAllDubs();

    Dub findOrCreateDubByName(String name);

    void saveDubs(List<Dub> dubs);

    void saveDub(Dub dub);

    void deleteDub(int dubId);
    void saveCategories(List<Category> categories);
    void deleteCategory(int categoryId);
}
