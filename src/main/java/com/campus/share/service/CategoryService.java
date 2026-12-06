package com.campus.share.service;

import com.campus.share.entity.Category;
import com.campus.share.entity.CategoryType;
import com.campus.share.repository.CategoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 分类服务：学科门类 / 课程 / 资料类型的增删改查与初始化种子数据。
 */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public List<Category> subjects() {
        return categoryRepository.findByTypeOrderByNameAsc(CategoryType.SUBJECT);
    }

    public List<Category> types() {
        return categoryRepository.findByTypeOrderByNameAsc(CategoryType.TYPE);
    }

    public List<Category> allCourses() {
        return categoryRepository.findByTypeOrderByNameAsc(CategoryType.COURSE);
    }

    /** 某学科下的课程列表。 */
    public List<Category> coursesOf(Long subjectId) {
        return categoryRepository.findByTypeAndParentIdOrderByNameAsc(CategoryType.COURSE, subjectId);
    }

    /** 按学科名称取课程（用于首页过滤栏）。 */
    public List<Category> coursesOfSubjectName(String subjectName) {
        if (subjectName == null || subjectName.isBlank()) {
            return List.of();
        }
        return categoryRepository.findByTypeAndName(CategoryType.SUBJECT, subjectName)
                .map(s -> categoryRepository.findByParentIdOrderByNameAsc(s.getId()))
                .orElse(List.of());
    }

    /** 学科 ID -> 名称 映射，用于模板展示课程归属。 */
    public Map<Long, String> subjectNameMap() {
        Map<Long, String> map = new LinkedHashMap<>();
        for (Category s : subjects()) {
            map.put(s.getId(), s.getName());
        }
        return map;
    }

    public Category create(CategoryType type, String name, Long parentId) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        String n = name.trim();
        if (n.length() > 32) {
            throw new IllegalArgumentException("分类名称过长（最多 32 字）");
        }
        if (type == CategoryType.COURSE) {
            if (parentId == null) {
                throw new IllegalArgumentException("课程必须隶属于一个学科");
            }
            Category parent = categoryRepository.findById(parentId)
                    .filter(c -> c.getType() == CategoryType.SUBJECT)
                    .orElseThrow(() -> new IllegalArgumentException("所属学科不存在"));
        }
        if (categoryRepository.existsByTypeAndName(type, n)) {
            throw new IllegalArgumentException("同级分类「" + n + "」已存在");
        }
        Category c = new Category();
        c.setType(type);
        c.setName(n);
        c.setParentId(parentId);
        return categoryRepository.save(c);
    }

    public void rename(Long id, String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        String n = name.trim();
        if (n.length() > 32) {
            throw new IllegalArgumentException("分类名称过长（最多 32 字）");
        }
        Category c = categoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("分类不存在"));
        categoryRepository.findByTypeAndName(c.getType(), n)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new IllegalArgumentException("同级分类「" + n + "」已存在");
                });
        c.setName(n);
        categoryRepository.save(c);
    }

    @Transactional
    public void delete(Long id) {
        Category c = categoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("分类不存在"));
        if (c.getType() == CategoryType.SUBJECT && categoryRepository.existsByParentId(id)) {
            throw new IllegalArgumentException("请先删除该学科下的课程");
        }
        categoryRepository.delete(c);
    }

    /** 首次启动时初始化默认分类体系（已有数据则跳过）。 */
    @Transactional
    public void seedIfEmpty() {
        if (categoryRepository.count() > 0) {
            return;
        }
        create(CategoryType.SUBJECT, "计算机", null);
        create(CategoryType.SUBJECT, "数学", null);
        create(CategoryType.SUBJECT, "英语", null);
        create(CategoryType.SUBJECT, "物理学", null);

        create(CategoryType.TYPE, "课件", null);
        create(CategoryType.TYPE, "真题", null);
        create(CategoryType.TYPE, "笔记", null);
        create(CategoryType.TYPE, "习题", null);

        create(CategoryType.COURSE, "数据结构", subjectId("计算机"));
        create(CategoryType.COURSE, "操作系统", subjectId("计算机"));
        create(CategoryType.COURSE, "计算机网络", subjectId("计算机"));
        create(CategoryType.COURSE, "Java 程序设计", subjectId("计算机"));
        create(CategoryType.COURSE, "高等数学", subjectId("数学"));
        create(CategoryType.COURSE, "线性代数", subjectId("数学"));
        create(CategoryType.COURSE, "大学英语", subjectId("英语"));
        create(CategoryType.COURSE, "大学物理", subjectId("物理学"));
    }

    private Long subjectId(String name) {
        return categoryRepository.findByTypeAndName(CategoryType.SUBJECT, name)
                .map(Category::getId)
                .orElse(null);
    }
}
