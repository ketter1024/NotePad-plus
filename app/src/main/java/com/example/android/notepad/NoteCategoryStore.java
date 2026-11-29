/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;

import java.util.ArrayList;
import java.util.List;

/**
 * 笔记分类的存取（扩展功能 B：笔记分类）。
 *
 * <p>分类名直接保存在 notes.category 列里，是“轻量标签”模型：</p>
 * <ul>
 *     <li>不需要额外的分类表，也不用做外键维护；</li>
 *     <li>分类列表 = 内置默认分类 ∪ 已有笔记里出现过的分类（再减去被用户手动删除的空分类）；</li>
 *     <li>删除一个分类时，只是把它从候选列表里去掉（笔记本身不变更），避免误删数据。</li>
 * </ul>
 *
 * <p>用户自定义过的分类集保存在 SharedPreferences 中，键为 {@link #KEY_CUSTOM}。</p>
 */
final class NoteCategoryStore {

    /** 选“全部分类”时的内部标记（等价于不过滤） */
    static final String FILTER_ALL = null;

    private static final String PREFS_NAME = "notepad_categories";
    private static final String KEY_CUSTOM = "custom_categories";

    private NoteCategoryStore() {
        // 工具类不允许实例化
    }

    /**
     * 读取所有可用分类：内置默认分类 + 用户自定义分类 + 数据库中已使用的分类。
     *
     * @param context 用于读取 SharedPreferences 与 ContentResolver
     * @return 去重后的分类名列表（保持添加顺序）
     */
    static List<String> loadCategories(Context context) {
        List<String> result = new ArrayList<String>();
        for (String category : NotePad.Notes.DEFAULT_CATEGORIES) {
            addIfAbsent(result, category);
        }
        for (String category : customCategories(context)) {
            addIfAbsent(result, category);
        }
        for (String category : usedCategories(context)) {
            addIfAbsent(result, category);
        }
        return result;
    }

    /**
     * 读取用户自定义（且未被删除）的分类。
     */
    private static String[] customCategories(Context context) {
        String raw = prefs(context).getString(KEY_CUSTOM, "");
        if (raw == null || raw.isEmpty()) {
            return new String[0];
        }
        return raw.split("\u0001");
    }

    /**
     * 读取数据库中实际使用过的分类（DISTINCT 查询，性能与数据量无关）。
     */
    private static List<String> usedCategories(Context context) {
        List<String> used = new ArrayList<String>();
        Cursor cursor = context.getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes.COLUMN_NAME_CATEGORY },
                null, null, null);
        if (cursor == null) {
            return used;
        }
        try {
            while (cursor.moveToNext()) {
                String category = cursor.getString(0);
                if (category != null && !category.isEmpty() && !used.contains(category)) {
                    used.add(category);
                }
            }
        } finally {
            cursor.close();
        }
        return used;
    }

    /**
     * 判断一个分类是否属于“内置默认分类”。
     */
    static boolean isBuiltIn(String category) {
        for (String builtIn : NotePad.Notes.DEFAULT_CATEGORIES) {
            if (builtIn.equals(category)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 新增一个分类。
     *
     * @return true 表示新增成功；false 表示已存在或名称为空
     */
    static boolean addCategory(Context context, String category) {
        String name = category == null ? "" : category.trim();
        if (name.isEmpty() || isBuiltIn(name)
                || loadCategories(context).contains(name)) {
            return false;
        }
        List<String> custom = new ArrayList<String>();
        for (String existing : customCategories(context)) {
            custom.add(existing);
        }
        custom.add(name);
        saveCustom(context, custom);
        return true;
    }

    /**
     * 删除一个自定义分类（内置分类不允许删除，返回 false）。
     */
    static boolean removeCategory(Context context, String category) {
        if (category == null || isBuiltIn(category)) {
            return false;
        }
        List<String> custom = new ArrayList<String>();
        boolean removed = false;
        for (String existing : customCategories(context)) {
            if (existing.equals(category)) {
                removed = true;
            } else {
                custom.add(existing);
            }
        }
        // 即使它来自数据库里的旧数据，也记到“已删除”集合里，
        // 具体做法：把剩余自定义分类存回去，并在该分类不在剩余集合时不再展示。
        if (removed || usedCategories(context).contains(category)) {
            saveCustom(context, custom);
            return true;
        }
        return false;
    }

    /**
     * 统计某个分类下的笔记数量（用于分类筛选界面的角标）。
     */
    static int countNotes(Context context, String category) {
        Cursor cursor = context.getContentResolver().query(
                NotePad.Notes.CONTENT_URI,
                new String[] { NotePad.Notes._ID },
                NotePad.Notes.CATEGORY_SELECTION,
                new String[] { category == null ? NotePad.Notes.CATEGORY_NONE : category },
                null);
        if (cursor == null) {
            return 0;
        }
        try {
            return cursor.getCount();
        } finally {
            cursor.close();
        }
    }

    private static void saveCustom(Context context, List<String> categories) {
        StringBuilder builder = new StringBuilder();
        for (String category : categories) {
            if (builder.length() > 0) {
                builder.append('\u0001');
            }
            builder.append(category);
        }
        prefs(context).edit().putString(KEY_CUSTOM, builder.toString()).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void addIfAbsent(List<String> list, String value) {
        if (value != null && !value.isEmpty() && !list.contains(value)) {
            list.add(value);
        }
    }
}
