package com.campus.share.entity;

/**
 * 分类类型：学科门类（顶级）、课程（挂在学校下）、资料类型（顶级）。
 */
public enum CategoryType {
    /** 学科门类 */
    SUBJECT,
    /** 课程（隶属于某个学科） */
    COURSE,
    /** 资料类型（课件/真题/笔记/习题） */
    TYPE
}
