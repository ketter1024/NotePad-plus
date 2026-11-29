/*
 * Copyright (C) 2007 The Android Open Source Project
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

import android.net.Uri;
import android.provider.BaseColumns;

/**
 * Defines a contract between the Note Pad content provider and its clients. A contract defines the
 * information that a client needs to access the provider as one or more data tables. A contract
 * is a public, non-extendable (final) class that contains constants defining column names and
 * URIs. A well-written client depends only on the constants in the contract.
 */
public final class NotePad {
    public static final String AUTHORITY = "com.google.provider.NotePad";

    // This class cannot be instantiated
    private NotePad() {
    }

    /**
     * Notes table contract
     */
    public static final class Notes implements BaseColumns {

        // This class cannot be instantiated
        private Notes() {}

        /**
         * The table name offered by this provider
         */
        public static final String TABLE_NAME = "notes";

        /*
         * URI definitions
         */

        /**
         * The scheme part for this provider's URI
         */
        private static final String SCHEME = "content://";

        /**
         * Path parts for the URIs
         */

        /**
         * Path part for the Notes URI
         */
        private static final String PATH_NOTES = "/notes";

        /**
         * Path part for the Note ID URI
         */
        private static final String PATH_NOTE_ID = "/notes/";

        /**
         * 0-relative position of a note ID segment in the path part of a note ID URI
         */
        public static final int NOTE_ID_PATH_POSITION = 1;

        /**
         * Path part for the Live Folder URI
         */
        private static final String PATH_LIVE_FOLDER = "/live_folders/notes";

        /**
         * The content:// style URL for this table
         */
        public static final Uri CONTENT_URI =  Uri.parse(SCHEME + AUTHORITY + PATH_NOTES);

        /**
         * The content URI base for a single note. Callers must
         * append a numeric note id to this Uri to retrieve a note
         */
        public static final Uri CONTENT_ID_URI_BASE
            = Uri.parse(SCHEME + AUTHORITY + PATH_NOTE_ID);

        /**
         * The content URI match pattern for a single note, specified by its ID. Use this to match
         * incoming URIs or to construct an Intent.
         */
        public static final Uri CONTENT_ID_URI_PATTERN
            = Uri.parse(SCHEME + AUTHORITY + PATH_NOTE_ID + "/#");

        /**
         * The content Uri pattern for a notes listing for live folders
         */
        public static final Uri LIVE_FOLDER_URI
            = Uri.parse(SCHEME + AUTHORITY + PATH_LIVE_FOLDER);

        /*
         * MIME type definitions
         */

        /**
         * The MIME type of {@link #CONTENT_URI} providing a directory of notes.
         */
        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/vnd.google.note";

        /**
         * The MIME type of a {@link #CONTENT_URI} sub-directory of a single
         * note.
         */
        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/vnd.google.note";

        /**
         * The default sort order for this table
         */
        public static final String DEFAULT_SORT_ORDER = "modified DESC";

        /*
         * 【扩展】排序与置顶（E）
         *
         * 置顶使用独立的一列 pinned（0/1），在 ORDER BY 中永远作为第一优先级，
         * 这样“置顶笔记始终在最前”与“用户选择的排序方式”可以同时生效。
         */

        /** 置顶列：1 = 置顶，0 = 普通 */
        public static final String COLUMN_NAME_PINNED = "pinned";

        /** 手工排序序号（越小越靠前），用于“自定义排序”模式下的置顶区内部排序 */
        public static final String COLUMN_NAME_SORT_ORDER = "sort_order";

        public static final int PINNED_TRUE = 1;
        public static final int PINNED_FALSE = 0;

        /*
         * 【扩展】笔记分类（B）
         */

        /** 分类列：保存分类名，空串表示“未分类” */
        public static final String COLUMN_NAME_CATEGORY = "category";

        /** 未分类笔记使用的分类名 */
        public static final String CATEGORY_NONE = "";

        /** 内置的默认分类，新建笔记时可以从中选择（用户也可自定义输入） */
        public static final String[] DEFAULT_CATEGORIES = {
                "工作", "生活", "学习", "想法",
        };

        /**
         * 只查询某个分类的 selection，参数为分类名。
         */
        public static final String CATEGORY_SELECTION = COLUMN_NAME_CATEGORY + " = ?";

        /*
         * 【扩展】彩色便签（A）
         */

        /** 背景色列：保存颜色序号（对应 NoteColors 中的调色板下标），0 表示默认无色 */
        public static final String COLUMN_NAME_COLOR = "color";

        /** 默认颜色下标 */
        public static final int COLOR_DEFAULT = 0;

        /**
         * 排序方式：按修改时间倒序（置顶优先）
         *
         * <p>排序键全部使用<b>带表名前缀的列名</b>（notes.pinned）。原因：查询走的是
         * {@code SQLiteQueryBuilder}，它会把投影里的列改写成 {@code notes.pinned} 等
         * 带前缀形式；如果在 ORDER BY 里写裸列名，部分查询形态下 SQLite 解析不到，
         * 会退化成“按 rowid 返回”，表现就是<b>置顶有时候不在最上面</b>。</p>
         */
        public static final String SORT_BY_MODIFIED =
                "notes.pinned DESC, notes.modified DESC";

        /**
         * 排序方式：按创建时间倒序（置顶优先）
         */
        public static final String SORT_BY_CREATED =
                "notes.pinned DESC, notes.created DESC";

        /**
         * 排序方式：按标题升序（置顶优先）
         */
        public static final String SORT_BY_TITLE =
                "notes.pinned DESC, notes.title COLLATE NOCASE ASC";

        /**
         * 排序方式：自定义顺序（置顶优先，sort_order 决定组内顺序）
         */
        public static final String SORT_BY_CUSTOM =
                "notes.pinned DESC, notes.sort_order ASC";

        /** 所有可选排序方式，顺序与界面菜单一致 */
        public static final String[] ALL_SORT_ORDERS = {
                SORT_BY_MODIFIED, SORT_BY_CREATED, SORT_BY_TITLE, SORT_BY_CUSTOM,
        };

        /*
         * Search related definitions
         */

        /**
         * 查询关键字在 selection 中的占位符。使用它可以让查询参数与列名解耦，
         * 避免把用户输入直接拼接到 SQL 中（防注入，也避免关键字中的 % 干扰 LIKE）。
         * SQLite 中 '?' 在 LIKE 表达式中可作为参数占位符使用。
         */
        public static final String SEARCH_PLACEHOLDER = "?";

        /**
         * 按“标题或内容”匹配关键字的 selection。
         * <p>调用方需传入两个参数，值形如 {@code "%关键字%"}，例如：</p>
         * <pre>
         * getContentResolver().query(Notes.CONTENT_URI, PROJECTION,
         *         Notes.SEARCH_SELECTION, new String[]{"%note%", "%note%"}, null);
         * </pre>
         */
        public static final String SEARCH_SELECTION =
                "title LIKE ? OR note LIKE ?";

        /**
         * 把用户输入的关键字包装成 LIKE 匹配串。
         *
         * @param keyword 原始关键字（可为 null）
         * @return 形如 {@code "%keyword%"} 的匹配串；关键字为空时返回 {@code "%%"}（匹配全部）
         */
        public static String buildLikePattern(String keyword) {
            String trimmed = keyword == null ? "" : keyword.trim();
            return "%" + trimmed + "%";
        }

        /**
         * 组合“关键字过滤 + 分类过滤”的 selection 参数。
         *
         * <p>两种条件都可能为空，这里动态收集参数，
         * 返回的顺序与 {@link #buildSelection} 中 {@code ?} 的出现顺序严格一致。</p>
         *
         * @param keyword  搜索关键字，为空表示不过滤
         * @param category 分类名，为 null 表示不按分类过滤；{@link #CATEGORY_NONE} 表示只看未分类
         * @return 对应的 selection 参数数组；两个条件都为空时返回 null
         */
        public static String[] buildSelectionArgs(String keyword, String category) {
            java.util.ArrayList<String> args = new java.util.ArrayList<String>();
            String normalizedKeyword = keyword == null ? "" : keyword.trim();
            if (!normalizedKeyword.isEmpty()) {
                args.add(buildLikePattern(normalizedKeyword));
                args.add(buildLikePattern(normalizedKeyword));
            }
            if (category != null) {
                args.add(category);
            }
            return args.isEmpty() ? null : args.toArray(new String[0]);
        }

        /**
         * 组合“关键字过滤 + 分类过滤”的 selection 子句。
         *
         * @param keyword  搜索关键字，为空表示不过滤
         * @param category 分类名，为 null 表示不按分类过滤；{@link #CATEGORY_NONE} 表示只看未分类
         * @return 形如 {@code (title LIKE ? OR note LIKE ?) AND category = ?} 的子句；
         *         两个条件都为空时返回 null
         */
        public static String buildSelection(String keyword, String category) {
            String normalizedKeyword = keyword == null ? "" : keyword.trim();
            boolean hasKeyword = !normalizedKeyword.isEmpty();
            boolean hasCategory = category != null;

            StringBuilder builder = new StringBuilder();
            if (hasKeyword) {
                builder.append('(').append(SEARCH_SELECTION).append(')');
            }
            if (hasCategory) {
                if (builder.length() > 0) {
                    builder.append(" AND ");
                }
                builder.append(CATEGORY_SELECTION);
            }
            return builder.length() == 0 ? null : builder.toString();
        }

        /*
         * Column definitions
         */

        /**
         * Column name for the title of the note
         * <P>Type: TEXT</P>
         */
        public static final String COLUMN_NAME_TITLE = "title";

        /**
         * Column name of the note content
         * <P>Type: TEXT</P>
         */
        public static final String COLUMN_NAME_NOTE = "note";

        /**
         * Column name for the creation timestamp
         * <P>Type: INTEGER (long from System.curentTimeMillis())</P>
         */
        public static final String COLUMN_NAME_CREATE_DATE = "created";

        /**
         * Column name for the modification timestamp
         * <P>Type: INTEGER (long from System.curentTimeMillis())</P>
         */
        public static final String COLUMN_NAME_MODIFICATION_DATE = "modified";
    }
}
