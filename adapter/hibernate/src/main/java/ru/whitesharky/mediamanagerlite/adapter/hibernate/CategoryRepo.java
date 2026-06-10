package ru.whitesharky.mediamanagerlite.adapter.hibernate;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.whitesharky.mediamanagerlite.domain.media.Category;
import ru.whitesharky.mediamanagerlite.domain.media.CategoryType;

import java.util.Optional;

public interface CategoryRepo extends JpaRepository<Category, Long> {
    Optional<Category> findByNameIgnoreCase(String name);
    @Query(value="SELECT category FROM categories WHERE name = :categoryName", nativeQuery = true)
    CategoryType getCategoryTypeByName(String categoryName);
}
