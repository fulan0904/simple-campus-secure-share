package com.campus.share.repository;

import com.campus.share.entity.Category;
import com.campus.share.entity.CategoryType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findByTypeOrderByNameAsc(CategoryType type);

    List<Category> findByTypeAndParentIdOrderByNameAsc(CategoryType type, Long parentId);

    List<Category> findByParentIdOrderByNameAsc(Long parentId);

    Optional<Category> findByTypeAndName(CategoryType type, String name);

    boolean existsByTypeAndName(CategoryType type, String name);

    boolean existsByParentId(Long parentId);
}
