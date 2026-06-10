package ru.whitesharky.mediamanagerlite.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ru.whitesharky.mediamanagerlite.adapter.dto.CategoriesDto;
import ru.whitesharky.mediamanagerlite.adapter.dto.DubsDto;
import ru.whitesharky.mediamanagerlite.adapter.dto.SettingsDto;
import ru.whitesharky.mediamanagerlite.domain.media.CategoryType;
import ru.whitesharky.mediamanagerlite.service.qbittorrent.QBitService;
import ru.whitesharky.mediamanagerlite.service.settings.SettingsService;


@Controller
@RequiredArgsConstructor
public class SettingsController {
    private final SettingsService settingsService;
    private final QBitService qBitService;
    @Value("${pref.domain}")
    private String domain;

    @GetMapping("/settings")
    public String newSettings(Model model) {
        model.addAttribute("settings", SettingsDto.from(settingsService.findCurrentSettings()));
        //ToDo Can't we just use a category?
        model.addAttribute("categoriesDto",
                CategoriesDto.from(settingsService.getCategories(), CategoryType.values()));
        model.addAttribute("dubsDto", DubsDto.from(settingsService.findAllDubs()));
        return "settings";
    }

    @PostMapping("/settings/category/save")
    public String categorySave(@ModelAttribute CategoriesDto categoriesDto) {
        settingsService.saveCategories(categoriesDto.getCategories());
        return "redirect:" + domain + "/settings";
    }

    @PostMapping("/settings/dub/save")
    public String dubSave(@ModelAttribute DubsDto dubsDto) {
        settingsService.saveDubs(dubsDto.getDubs());
        return "redirect:" + domain + "/settings";
    }

    @GetMapping("/settings/category/delete")
    public String categoryDel(@RequestParam(name = "categoryId") int categoryId) {
        settingsService.deleteCategory(categoryId);
        return "redirect:" + domain + "/settings";
    }

    @GetMapping("/settings/dub/delete")
    public String dubDel(@RequestParam(name = "dubId") int dubId) {
        settingsService.deleteDub(dubId);
        return "redirect:" + domain + "/settings";
    }

    @PostMapping("/settings/save")
    public String settingsSave(@Valid @ModelAttribute("settings") SettingsDto settingsDto) {
        settingsService.saveSettings(settingsDto);
        qBitService.reloadAPI();
        return "redirect:" + domain + "/settings";
    }
}