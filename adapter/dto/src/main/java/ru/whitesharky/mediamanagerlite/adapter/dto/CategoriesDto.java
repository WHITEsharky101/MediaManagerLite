package ru.whitesharky.mediamanagerlite.adapter.dto;

import lombok.Getter;
import lombok.Setter;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.CategoryType;

import java.util.List;

@Getter
@Setter
public class CategoriesDto {
    private List<Category> categories;
    private CategoryType[] categoryTypes;

    public static CategoriesDto from(List<Category> categories, CategoryType[] categoryTypes) {
       var dto =  new CategoriesDto();
       dto.setCategories(categories);
       dto.setCategoryTypes(categoryTypes);
       return dto;
    }
}
