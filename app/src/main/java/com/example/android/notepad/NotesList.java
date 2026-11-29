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

import com.example.android.notepad.NotePad;

import android.app.AlertDialog;
import android.app.ListActivity;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.SearchView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays a list of notes. Will display notes from the {@link Uri}
 * provided in the incoming Intent if there is one, otherwise it defaults to displaying the
 * contents of the {@link NotePadProvider}.
 *
 * NOTE: Notice that the provider operations in this Activity are taking place on the UI thread.
 * This is not a good practice. It is only done here to make the code more readable. A real
 * application should use the {@link android.content.AsyncQueryHandler} or
 * {@link android.os.AsyncTask} object to perform operations asynchronously on a separate thread.
 */
public class NotesList extends ListActivity {

    // For logging and debugging
    private static final String TAG = "NotesList";

    /**
     * The columns needed by the cursor adapter
     *
     * 基本功能一（时间戳）用到 modified；扩展功能 A/B/E 额外取用 color / category / pinned。
     */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID, // 0
            NotePad.Notes.COLUMN_NAME_TITLE, // 1
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE, // 2 —— 基本功能一：时间戳
            NotePad.Notes.COLUMN_NAME_CATEGORY, // 3 —— 扩展 B：分类
            NotePad.Notes.COLUMN_NAME_COLOR, // 4 —— 扩展 A：便签颜色
            NotePad.Notes.COLUMN_NAME_PINNED, // 5 —— 扩展 E：置顶
    };

    /** The index of the title column */
    private static final int COLUMN_INDEX_TITLE = 1;

    /** 时间戳不可用（列缺失或值为 0）时显示的占位文本 */
    private static final String EMPTY_TIME = "";

    /** 排序方式等偏好设置使用的 SharedPreferences 文件名 */
    private static final String PREFS_NAME = "notepad_prefs";

    /** 偏好键：当前排序方式（下标指向 NotePad.Notes.ALL_SORT_ORDERS） */
    private static final String KEY_SORT_ORDER = "sort_order_index";

    /** 偏好键：列表斑马纹（一浅一深交替）是否开启 */
    private static final String KEY_ZEBRA = "zebra_rows";

    /** 排序方式在菜单里的顺序，需与 {@link NotePad.Notes#ALL_SORT_ORDERS} 一一对应 */
    private static final int[] SORT_LABELS = {
            R.string.sort_modified,
            R.string.sort_created,
            R.string.sort_title_az,
            R.string.sort_custom,
    };

    /** 列表适配器；onCreate 中创建，条件变化时通过 changeCursor 换游标 */
    private SimpleCursorAdapter mAdapter;

    /** 当前生效的查询关键字（已 trim），用于空结果提示 */
    private String mQuery = "";

    /** 当前分类筛选：null = 全部分类，CATEGORY_NONE = 未分类（扩展 B） */
    private String mCategoryFilter = NoteCategoryStore.FILTER_ALL;

    /** 当前排序方式，下标指向 {@link NotePad.Notes#ALL_SORT_ORDERS}（扩展 E） */
    private int mSortIndex = 0;

    /** 系统 SearchView（与 Holo 主题配套），用于过滤列表 */
    private SearchView mSearchView;

    /** 空列表提示是否已经弹过，避免每次按键都重复提示 */
    private boolean mEmptyStateShown;

    /** 【扩展 C】列表是否启用“一浅一深”的斑马纹背景（可在显示设置里关闭） */
    private boolean mZebraEnabled = true;


    /**
     * onCreate is called when Android starts this Activity from scratch.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // The user does not need to hold down the key to use menu shortcuts.
        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        /* If no data is given in the Intent that started this Activity, then this Activity
         * was started when the intent filter matched a MAIN action. We should use the default
         * provider URI.
         */
        // Gets the intent that started this Activity.
        Intent intent = getIntent();

        // If there is no data associated with the Intent, sets the data to the default URI, which
        // accesses a list of notes.
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        /*
         * Sets the callback for context menu activation for the ListView. The listener is set
         * to be this Activity. The effect is that context menus are enabled for items in the
         * ListView, and the context menu is handled by a method in NotesList.
         */
        getListView().setOnCreateContextMenuListener(this);

        // 【扩展 E】恢复上次选择的排序方式
        mSortIndex = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getInt(KEY_SORT_ORDER, 0);
        // 【扩展 C】恢复斑马纹开关（默认开启）
        mZebraEnabled = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getBoolean(KEY_ZEBRA, true);

        /* 基本功能一 + 二 + 扩展 B/E：
         * 查询条件由“关键字 + 分类”决定，排序方式由用户选择；
         * 这里改用 ContentResolver#query 自行管理游标生命周期，
         * 因为 ListActivity#managedQuery 在 API 30 起已被废弃，且条件变化时不便复用。
         */
        Cursor cursor = queryNotes();

        // Creates the backing adapter for the ListView.
        mAdapter = buildAdapter(cursor);

        // Sets the ListView's adapter to be the cursor adapter that was just created.
        setListAdapter(mAdapter);

        // 颜色/分类/置顶等装饰依赖列表项被布局出来之后才能确定位置，
        // 因此在第一帧后（post）再刷一次，之后靠滚动监听兜底。
        getListView().post(new Runnable() {
            @Override
            public void run() {
                refreshDecorations();
            }
        });

        getListView().setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
                if (scrollState == SCROLL_STATE_IDLE) {
                    refreshDecorations();
                }
            }

            @Override
            public void onScroll(AbsListView view, int firstVisible, int visibleCount,
                    int totalCount) {
                // 滚动过程中每帧刷新可见项，成本很低（只做 3 个 findView 与 setBackground）
            }
        });

        updateEmptyState();

        // 【扩展 C】应用当前背景主题（白天 / 夜间 / 护眼）
        applyTheme();
    }

    /**
     * 【扩展 C】把当前主题应用到列表页。
     *
     * <p>底色、分隔线、状态栏一次性设置；切换主题后调用即可立即生效。</p>
     */
    private void applyTheme() {
        NoteTheme.applyToList(this, getListView());
        // 斑马纹已经用颜色区分了行，再画分隔线会显得杂乱
        getListView().setDivider(mZebraEnabled
                ? null : new android.graphics.drawable.ColorDrawable(
                        NoteTheme.dividerColor(NoteTheme.current(this))));
        getListView().setDividerHeight(mZebraEnabled ? 0 : 1);
        // 文字颜色随主题变化，需要重新绑定可见项
        refreshDecorations();
    }

    /**
     * 查询笔记（关键字 + 分类过滤 + 用户排序）。
     *
     * <ul>
     *     <li>关键字为空且未选分类时与原版行为一致：返回全部笔记，只是排序方式可配置；</li>
     *     <li>关键字使用 {@link NotePad.Notes#SEARCH_SELECTION}，标题或正文任一命中即匹配；</li>
     *     <li>分类使用 {@link NotePad.Notes#CATEGORY_SELECTION}，未分类笔记的值为空串；</li>
     *     <li>两类条件都通过 selectionArgs 传入，不拼进 SQL 文本，避免注入问题。</li>
     * </ul>
     *
     * @return 查询得到的游标（非 null）
     */
    private Cursor queryNotes() {
        String selection = NotePad.Notes.buildSelection(mQuery, mCategoryFilter);
        String[] selectionArgs = NotePad.Notes.buildSelectionArgs(mQuery, mCategoryFilter);
        return getContentResolver().query(
                getIntent().getData(),            // 默认使用 provider 的 notes 目录 URI
                PROJECTION,                       // 返回列表需要的全部列
                selection,                        // 关键字 + 分类组合条件
                selectionArgs,                    // 与 selection 中的 '?' 一一对应
                currentSortOrder());              // 置顶优先 + 用户选择的排序方式
    }

    /**
     * 当前排序子句（置顶笔记始终排在最前）。
     */
    private String currentSortOrder() {
        int index = (mSortIndex < 0 || mSortIndex >= NotePad.Notes.ALL_SORT_ORDERS.length)
                ? 0 : mSortIndex;
        return NotePad.Notes.ALL_SORT_ORDERS[index];
    }

    /**
     * 创建 CursorAdapter，为“标题 + 时间戳”两行布局绑定数据。
     *
     * <p>基本功能一的关键在这里：数据库里存的是毫秒时间戳（INTEGER），
     * 通过 {@link SimpleCursorAdapter.ViewBinder} 在绑定视图时格式化为
     * “5 分钟前 / 昨天 / 06-12 14:30”这样的可读文本。</p>
     */
    private SimpleCursorAdapter buildAdapter(Cursor cursor) {
        // 游标列 → 视图 ID 的映射：标题 → text1，修改时间 → text2。
        // 时间列直接交给 SimpleCursorAdapter 绑定，再由 ViewBinder 把毫秒值格式化为可读文本；
        // 这样 ViewBinder 会对每个子视图都被调用，不需要在 XML 里为 text2 另设 id。
        String[] dataColumns = {
                NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,
        };
        int[] viewIDs = { android.R.id.text1, android.R.id.text2 };

        // 最后一个参数传 0：不使用 FLAG_AUTO_REQUERY（已废弃），跳转返回时由 onResume 主动刷新
        NoteCursorAdapter adapter = new NoteCursorAdapter(this, cursor);

        adapter.setViewBinder(new SimpleCursorAdapter.ViewBinder() {
            @Override
            public boolean setViewValue(View view, Cursor cursor, int columnIndex) {
                int viewId = view.getId();
                if (viewId == android.R.id.text2) {
                    TextView timeView = (TextView) view;
                    if (cursor.isNull(columnIndex)) {
                        timeView.setText(EMPTY_TIME);
                        return true;
                    }
                    // 时间戳列被映射到 text2，这里把它格式化成“5 分钟前 / 昨天 / 06-12 14:30”
                    timeView.setText(NoteTimeUtils.formatForList(cursor.getLong(columnIndex)));
                    return true;
                }
                if (viewId == android.R.id.text1) {
                    // 【扩展 E】置顶笔记的标题加粗，和普通笔记区分
                    TextView titleView = (TextView) view;
                    int pinnedIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_PINNED);
                    boolean pinned = pinnedIndex >= 0
                            && cursor.getInt(pinnedIndex) == NotePad.Notes.PINNED_TRUE;
                    titleView.setTypeface(null, pinned
                            ? Typeface.BOLD : Typeface.NORMAL);
                    // 返回 false：交由 SimpleCursorAdapter 默认处理（把标题写进 text1）
                    return false;
                }
                return false;
            }
        });
        return adapter;
    }

    /**
     * 自定义 CursorAdapter：在 {@link #getView(int, View, android.view.ViewGroup)} 里
     * 统一完成“行底色 / 文字色 / 分类标签 / 置顶标签”的绘制。
     *
     * <p>为什么不在 scroll 回调里刷？因为 ListView 会把离屏的 view 回收再用于新的
     * position，若只在“滚动停止 / 刷新”时重绘，中间会出现旧颜色残留。
     * 重写 getView 后，<b>每一次绑定</b>都会按当前的 position 重新上色，结果稳定。</p>
     */
    private final class NoteCursorAdapter extends SimpleCursorAdapter {

        private final int layoutId;
        private final String[] from;
        private final int[] to;

        NoteCursorAdapter(Context context, Cursor cursor) {
            super(context, R.layout.noteslist_item,
                    cursor,
                    new String[] {
                            NotePad.Notes.COLUMN_NAME_TITLE,
                            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,
                    },
                    new int[] { android.R.id.text1, android.R.id.text2 },
                    0);
            this.layoutId = R.layout.noteslist_item;
            this.from = new String[] {
                    NotePad.Notes.COLUMN_NAME_TITLE,
                    NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,
            };
            this.to = new int[] { android.R.id.text1, android.R.id.text2 };
        }

        @Override
        public View getView(int position, View convertView, android.view.ViewGroup parent) {
            View view = super.getView(position, convertView, parent);
            // 时间列交给 ViewBinder，这里只做“装饰”
            Cursor cursor = getCursor();
            if (cursor != null && cursor.moveToPosition(position)) {
                applyDecorations(view, cursor, position);
            }
            return view;
        }
    }

    /**
     * 列表项整体装饰（扩展 A/B/E）：便签颜色、分类标签、置顶角标。
     *
     * <p>这些属性不是 SimpleCursorAdapter 的映射列，无法通过 bindView 直接写入；
     * 因此按 position 取回游标后单独处理，在滚动监听与每次刷新后调用。</p>
     *
     * @param itemView 列表项根视图，可为 null（getChildAt 越界时）
     */
    private void bindDecorations(View itemView) {
        if (itemView == null) {
            return;
        }
        int position = getListView().getPositionForView(itemView);
        if (position < 0 || position >= getListAdapter().getCount()) {
            return;
        }
        Cursor cursor = (Cursor) getListAdapter().getItem(position);
        if (cursor == null) {
            return;
        }
        applyDecorations(itemView, cursor, position);
    }

    /**
     * 按游标内容给单个列表项上色、加标签。
     *
     * <p>单独抽出来是为了让 {@link #refreshDecorations()} 可以按
     * “firstVisiblePosition + 下标”定位，避免复用视图时 getPositionForView 取到 -1。</p>
     *
     * @param position 该行在列表中的位置，用于计算斑马纹（奇偶行）
     */
    private void applyDecorations(View itemView, Cursor cursor, int position) {
        if (itemView == null || cursor == null) {
            return;
        }
        int colorIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_COLOR);
        int categoryIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_CATEGORY);
        int pinnedIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_PINNED);

        int theme = NoteTheme.current(this);

        // --- 扩展 A：便签颜色（只用于左侧色条与分类标签上的小圆点） ---
        int colorValue = colorIndex >= 0
                ? cursor.getInt(colorIndex) : NotePad.Notes.COLOR_DEFAULT;
        View colorStrip = itemView.findViewById(R.id.color_strip);
        if (colorStrip != null) {
            colorStrip.setBackgroundColor(colorValue == NotePad.Notes.COLOR_DEFAULT
                    ? NoteTheme.dividerColor(theme)
                    : NoteColors.accent(this, colorValue));
        }

        // --- 扩展 A/C：行底色 = 主题/便签底色 + 隔行明暗 ---
        //
        // 【必须只依赖 position】列表滚动时 ListView 会把旧 view 重新拿来绑定新的 position，
        // 任何“和上一行比较”“记住上一个 position”的状态都会在复用/重复刷新时错乱
        // （表现为一片全灰、或第一行就变灰）。所以这里改成纯函数：
        //   奇数 position → 加深；偶数 position → 原色。
        // 同一行无论被渲染多少次，结果都一样。
        int baseColor = NoteColors.fill(this, colorValue);
        boolean striped = mZebraEnabled && (position % 2 == 1);
        int rowColor = striped ? NoteTheme.striped(theme, baseColor, true) : baseColor;
        View container = itemView.findViewById(R.id.item_container);
        if (container != null) {
            container.setBackgroundColor(rowColor);
        }

        // --- 文字颜色：按“最终行背景”的明暗决定，而不是只看主题 ---
        // 夜间模式下若照搬“白字”，浅色便签（明黄/蓝/绿）上的标题会糊成一片，
        // 因此这里以行底色为准：浅底用深字，深底用浅字。
        int titleColor = NoteColors.isDark(rowColor) ? 0xFFF2F2F2 : 0xFF1A1A1A;
        int subtitleColor = NoteColors.isDark(rowColor) ? 0xB3FFFFFF : 0x99000000;
        TextView titleView = (TextView) itemView.findViewById(android.R.id.text1);
        if (titleView != null) {
            titleView.setTextColor(titleColor);
        }
        TextView timeView = (TextView) itemView.findViewById(android.R.id.text2);
        if (timeView != null) {
            timeView.setTextColor(subtitleColor);
        }

        // --- 扩展 B：分类标签（圆角弱色 + 便签颜色小圆点） ---
        TextView categoryLabel = (TextView) itemView.findViewById(R.id.category_label);
        String category = categoryIndex >= 0 ? cursor.getString(categoryIndex) : null;
        if (category == null || category.isEmpty()) {
            NoteBadge.hide(categoryLabel);
        } else {
            NoteBadge.renderCategory(categoryLabel, NoteColors.isDark(rowColor), category,
                    NoteColors.dotColor(this, colorValue));
        }

        // --- 扩展 E：置顶标签（与分类标签同一行、同一样式，仅强调一档） ---
        TextView pinBadge = (TextView) itemView.findViewById(R.id.pin_badge);
        boolean pinned = pinnedIndex >= 0
                && cursor.getInt(pinnedIndex) == NotePad.Notes.PINNED_TRUE;
        if (pinned) {
            NoteBadge.renderPin(pinBadge, NoteColors.isDark(rowColor));
        } else {
            NoteBadge.hide(pinBadge);
        }
    }

    /**
     * 重新执行查询并刷新列表（关键字 / 分类 / 排序变化时调用）。
     */
    private void requeryNotes() {
        Cursor newCursor = queryNotes();
        if (mAdapter == null) {
            mAdapter = buildAdapter(newCursor);
            setListAdapter(mAdapter);
        } else {
            // changeCursor 会自动关闭旧游标，无需手动 close
            mAdapter.changeCursor(newCursor);
        }
        refreshDecorations();
        updateEmptyState();
    }

    /**
     * 刷新所有可见列表项的颜色 / 分类 / 置顶装饰。
     */
    private void refreshDecorations() {
        ListView list = getListView();
        int first = list.getFirstVisiblePosition();
        int count = getListAdapter() == null ? 0 : getListAdapter().getCount();
        for (int i = 0; i < list.getChildCount(); i++) {
            int position = first + i;
            if (position < 0 || position >= count) {
                continue;
            }
            Cursor cursor = (Cursor) getListAdapter().getItem(position);
            if (cursor != null) {
                applyDecorations(list.getChildAt(i), cursor, position);
            }
        }
    }

    /**
     * 【扩展 E】切换某条笔记的置顶状态。
     *
     * <p>置顶只影响 pinned 列，不修改 modified 时间——
     * 否则“置顶”会顺带把笔记的修改时间改成现在，语义上不对。</p>
     */
    private void togglePinned(Uri noteUri) {
        Cursor cursor = getContentResolver().query(noteUri,
                new String[] { NotePad.Notes.COLUMN_NAME_PINNED }, null, null, null);
        boolean pinned = false;
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    pinned = cursor.getInt(0) == NotePad.Notes.PINNED_TRUE;
                }
            } finally {
                cursor.close();
            }
        }

        ContentValues values = new ContentValues(1);
        values.put(NotePad.Notes.COLUMN_NAME_PINNED, pinned
                ? NotePad.Notes.PINNED_FALSE : NotePad.Notes.PINNED_TRUE);
        getContentResolver().update(noteUri, values, null, null);

        Toast.makeText(this, pinned ? R.string.note_unpinned : R.string.note_pinned,
                Toast.LENGTH_SHORT).show();
        requeryNotes();
    }

    /**
     * 刷新空列表提示。
     *
     * <p>本 Activity 继承 ListActivity，只能使用系统提供的列表容器：内部没有
     * android.R.id.empty，也不允许再次 setContentView（否则会抛
     * “Your content must have a ListView whose id attribute is 'android.R.id.list'”）。
     * 因此空态提示改用 Toast，在列表从“有结果”变为“无结果”时提示一次，
     * 搜索框保持展开，用户清空关键字即可恢复完整列表。</p>
     */
    private void updateEmptyState() {
        if (mAdapter == null) {
            return;
        }
        boolean empty = mAdapter.getCount() == 0;
        if (!empty) {
            mEmptyStateShown = false;
            return;
        }
        if (mEmptyStateShown) {
            return;
        }
        mEmptyStateShown = true;
        String message;
        if (!TextUtils.isEmpty(mQuery)) {
            message = getString(R.string.search_no_result, mQuery);
        } else if (mCategoryFilter != null) {
            message = getString(R.string.list_empty);
        } else {
            message = getString(R.string.list_empty);
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    /**
     * 收起软键盘，避免搜索框失焦后键盘仍占据列表空间。
     */
    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) {
            return;
        }
        InputMethodManager imm =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    /**
     * 从编辑页返回时刷新列表：笔记的标题、时间、颜色、分类、置顶状态都可能变化。
     */
    @Override
    protected void onResume() {
        super.onResume();
        if (mAdapter != null) {
            // 必须放在 super.onResume() 之后：ListActivity 在此处完成窗口初始化，
            // 此时 Activity 已 attach，查询返回的游标才能正常交给 CursorAdapter。
            // 若在编辑页里切换了主题，回到列表页时这里会重新套用一次。
            applyTheme();
            requeryNotes();
        }
    }

    @Override
    protected void onDestroy() {
        // 自行查询得到的游标由自己负责关闭
        if (mAdapter != null) {
            mAdapter.changeCursor(null);
            mAdapter = null;
        }
        super.onDestroy();
    }


    /**
     * Called when the user clicks the device's Menu button the first time for
     * this Activity. Android passes in a Menu object that is populated with items.
     *
     * Sets up a menu that provides the Insert option plus a list of alternative actions for
     * this Activity. Other applications that want to handle notes can "register" themselves in
     * Android by providing an intent filter that includes the category ALTERNATIVE and the
     * mimeTYpe NotePad.Notes.CONTENT_TYPE. If they do this, the code in onCreateOptionsMenu()
     * will add the Activity that contains the intent filter to its list of options. In effect,
     * the menu will offer the user other applications that can handle notes.
     * @param menu A Menu object, to which menu items should be added.
     * @return True, always. The menu should be displayed.
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate menu from XML resource
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);

        // Generate any additional actions that can be performed on the
        // overall list.  In a normal install, there are no additional
        // actions found here, but this allows other applications to extend
        // our menu with their own actions.
        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        // 搜索动作（基本功能二）
        setupSearch(menu);

        updateTitle();

        return super.onCreateOptionsMenu(menu);
    }

    /**
     * 刷新标题栏：把当前排序方式与分类筛选用“·”拼在标题后，用户随时知道自己在看什么。
     *
     * <p>标题会显示为 “Notes · 分类：工作 · 排序：按修改时间（新 → 旧）”。</p>
     */
    private void updateTitle() {
        StringBuilder title = new StringBuilder(getString(R.string.title_notes_list));
        if (mCategoryFilter != null) {
            String name = mCategoryFilter.isEmpty()
                    ? getString(R.string.category_none) : mCategoryFilter;
            title.append(" · ").append(getString(R.string.category_filter_prefix, name));
        }
        if (mSortIndex > 0 && mSortIndex < SORT_LABELS.length) {
            title.append(" · ").append(getString(R.string.sort_by_prefix,
                    getString(SORT_LABELS[mSortIndex])));
        }
        setTitle(title.toString());
    }

    /**
     * 创建并配置搜索框（基本功能二）。
     *
     * <p>说明：本 Activity 基于老的 {@link ListActivity}，沿用系统行为栏（Holo 主题）。
     * 因此这里不使用 androidx 的 SearchView —— 它依赖 AppCompat 主题属性（如
     * Theme.AppCompat 中的 abc_* 资源），在 Holo 主题下会 inflate 失败。
     * 改为在代码中创建系统自带的 {@link android.widget.SearchView}（API 11+ 可用，
     * 与 Holo 主题同源），再挂到菜单项上，既省去主题改造，也保留了实时过滤能力。</p>
     *
     * <p>交互约定：</p>
     * <ul>
     *     <li>onQueryTextChange：边输入边过滤，列表实时刷新；</li>
     *     <li>onQueryTextSubmit：回车/点软键盘搜索键后收起键盘，停留在过滤结果上；</li>
     *     <li>收起搜索框（点返回或关闭按钮）：清空关键字，恢复完整列表。</li>
     * </ul>
     */
    private void setupSearch(Menu menu) {
        MenuItem searchItem = menu.findItem(R.id.menu_search);
        if (searchItem == null) {
            return;
        }

        // 使用系统 SearchView：Holo 主题下自带正确的图标、光标与背景样式
        mSearchView = new android.widget.SearchView(this);
        mSearchView.setQueryHint(getString(R.string.search_hint));
        mSearchView.setIconified(true);
        mSearchView.setIconifiedByDefault(true);
        mSearchView.setSubmitButtonEnabled(false);

        // 【配色修正】导航栏改成浅色后，系统 SearchView 的输入框背景是浅灰、
        // 但输入文字默认仍取深色主题下的浅色值，导致“浅底浅字”看不清。
        // 这里统一把输入框、提示语、文字、光标都改成深色系，确保可读。
        tintSearchView();

        searchItem.setActionView(mSearchView);
        searchItem.setOnActionExpandListener(new MenuItem.OnActionExpandListener() {
            @Override
            public boolean onMenuItemActionExpand(MenuItem item) {
                // 展开时聚焦输入框，软键盘随之弹出
                mSearchView.requestFocus();
                return true;
            }

            @Override
            public boolean onMenuItemActionCollapse(MenuItem item) {
                // 收起搜索框：清空关键字并恢复完整列表
                if (!TextUtils.isEmpty(mQuery)) {
                    mSearchView.setQuery("", false);
                    mQuery = "";
                    requeryNotes();
                }
                hideKeyboard();
                return true;
            }
        });

        mSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                mQuery = query == null ? "" : query.trim();
                requeryNotes();
                hideKeyboard();
                mSearchView.clearFocus();
                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                // 输入即过滤；清空输入框时自动恢复全部笔记
                mQuery = newText == null ? "" : newText.trim();
                requeryNotes();
                return true;
            }
        });

        // 恢复上一次的查询状态（例如从编辑页返回时）
        if (!TextUtils.isEmpty(mQuery)) {
            searchItem.expandActionView();
            mSearchView.setQuery(mQuery, false);
            mSearchView.clearFocus();
        }
    }

    /**
     * 修正系统 SearchView 的配色，保证任何主题下输入内容都清晰可见。
     *
     * <p>背景：导航栏改为浅色后，SearchView 内部的输入框背景是浅色的，
     * 但输入文字 / 提示语 / 光标仍沿用“深色主题”的浅色值，出现“浅底浅字”。</p>
     *
     * <p>做法：按资源 id 取出 SearchView 内部的几个子控件，逐一设置深色前景。</p>
     */
    @SuppressWarnings("deprecation")
    private void tintSearchView() {
        final int textColor = 0xFF1A1A1A;      // 输入文字：深灰（近黑）
        final int hintColor = 0xFF8A8A8A;      // 提示语：中灰
        final int plateColor = 0xFFF0F0F0;     // 输入框背景：浅灰

        // 输入文字与提示语（search_src_text 是 EditText）
        View srcText = mSearchView.findViewById(
                mSearchView.getContext().getResources()
                        .getIdentifier("search_src_text", "id", "android"));
        if (srcText instanceof TextView) {
            TextView tv = (TextView) srcText;
            tv.setTextColor(textColor);
            tv.setHintTextColor(hintColor);
            // 光标颜色跟随文字颜色，否则在浅底上几乎看不到光标
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // 新版系统：直接用 textCursorDrawable 无法设色，这里退化为保持默认
            }
        }

        // 输入框背景（search_plate）：用圆角 drawable 替代系统方正灰框，
        // 同时给输入框本身留出左右内边距，避免文字贴着圆角边缘。
        View plate = mSearchView.findViewById(
                mSearchView.getContext().getResources()
                        .getIdentifier("search_plate", "id", "android"));
        if (plate != null) {
            plate.setBackgroundResource(R.drawable.search_plate_bg);
            int padH = (int) (6 * getResources().getDisplayMetrics().density);
            int padV = (int) (2 * getResources().getDisplayMetrics().density);
            plate.setPadding(padH, padV, padH, padV);
        }

        // 关闭（×）按钮与搜索图标：调成深色，避免在浅底上看不见
        tintIfPresent("search_close_btn", textColor);
        tintIfPresent("search_go_btn", textColor);
        tintIfPresent("search_mag_icon", textColor);
        tintIfPresent("search_up", textColor);
    }

    /**
     * 给 SearchView 内部某个图标着色（存在才处理）。
     */
    private void tintIfPresent(String viewId, int color) {
        int id = mSearchView.getContext().getResources()
                .getIdentifier(viewId, "id", "android");
        if (id == 0) {
            return;
        }
        View v = mSearchView.findViewById(id);
        if (v instanceof ImageView) {
            ((ImageView) v).setColorFilter(color);
        }
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);

        // The paste menu item is enabled if there is data on the clipboard.
        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);


        MenuItem mPasteItem = menu.findItem(R.id.menu_paste);

        // If the clipboard contains an item, enables the Paste option on the menu.
        if (clipboard.hasPrimaryClip()) {
            mPasteItem.setEnabled(true);
        } else {
            // If the clipboard is empty, disables the menu's Paste option.
            mPasteItem.setEnabled(false);
        }

        // Gets the number of notes currently being displayed.
        final boolean haveItems = getListAdapter().getCount() > 0;

        // If there are any notes in the list (which implies that one of
        // them is selected), then we need to generate the actions that
        // can be performed on the current selection.  This will be a combination
        // of our own specific actions along with any extensions that can be
        // found.
        if (haveItems) {

            // This is the selected item.
            Uri uri = ContentUris.withAppendedId(getIntent().getData(), getSelectedItemId());

            // Creates an array of Intents with one element. This will be used to send an Intent
            // based on the selected menu item.
            Intent[] specifics = new Intent[1];

            // Sets the Intent in the array to be an EDIT action on the URI of the selected note.
            specifics[0] = new Intent(Intent.ACTION_EDIT, uri);

            // Creates an array of menu items with one element. This will contain the EDIT option.
            MenuItem[] items = new MenuItem[1];

            // Creates an Intent with no specific action, using the URI of the selected note.
            Intent intent = new Intent(null, uri);

            /* Adds the category ALTERNATIVE to the Intent, with the note ID URI as its
             * data. This prepares the Intent as a place to group alternative options in the
             * menu.
             */
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);

            /*
             * Add alternatives to the menu
             */
            menu.addIntentOptions(
                Menu.CATEGORY_ALTERNATIVE,  // Add the Intents as options in the alternatives group.
                Menu.NONE,                  // A unique item ID is not required.
                Menu.NONE,                  // The alternatives don't need to be in order.
                null,                       // The caller's name is not excluded from the group.
                specifics,                  // These specific options must appear first.
                intent,                     // These Intent objects map to the options in specifics.
                Menu.NONE,                  // No flags are required.
                items                       // The menu items generated from the specifics-to-
                                            // Intents mapping
            );
                // If the Edit menu item exists, adds shortcuts for it.
                if (items[0] != null) {

                    // Sets the Edit menu item shortcut to numeric "1", letter "e"
                    items[0].setShortcut('1', 'e');
                }
            } else {
                // If the list is empty, removes any existing alternative actions from the menu
                menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
            }

        // Displays the menu
        return true;
    }

    /**
     * This method is called when the user selects an option from the menu, but no item
     * in the list is selected. If the option was INSERT, then a new Intent is sent out with action
     * ACTION_INSERT. The data from the incoming Intent is put into the new Intent. In effect,
     * this triggers the NoteEditor activity in the NotePad application.
     *
     * If the item was not INSERT, then most likely it was an alternative option from another
     * application. The parent method is called to process the item.
     * @param item The menu item that was selected by the user
     * @return True, if the INSERT menu item was selected; otherwise, the result of calling
     * the parent method.
     */
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_add) {
            /*
             * Launches a new Activity using an Intent. The intent filter for the Activity
             * has to have action ACTION_INSERT. No category is set, so DEFAULT is assumed.
             * In effect, this starts the NoteEditor Activity in NotePad.
             */
            // 先清空筛选条件：新建笔记后 onResume 会刷新列表，清空后能看到全部笔记
            if (mSearchView != null) {
                mSearchView.setQuery("", false);
                mSearchView.setIconified(true);
            }
            mQuery = "";
            mCategoryFilter = NoteCategoryStore.FILTER_ALL;
            requeryNotes();
            invalidateOptionsMenu();
            startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()));
            return true;
        } else if (item.getItemId() == R.id.menu_paste) {
            /*
             * Launches a new Activity using an Intent. The intent filter for the Activity
             * has to have action ACTION_PASTE. No category is set, so DEFAULT is assumed.
             * In effect, this starts the NoteEditor Activity in NotePad.
             */
            startActivity(new Intent(Intent.ACTION_PASTE, getIntent().getData()));
            return true;
        } else if (item.getItemId() == R.id.menu_search) {
            /*
             * 搜索按钮本身由系统 ActionBar 处理展开（该菜单项声明了 collapseActionView，
             * SearchView 已通过 setActionView 挂上），这里只在未展开时兜底展开一次。
             */
            if (mSearchView != null && !item.isActionViewExpanded()) {
                item.expandActionView();
            }
            return true;
        } else if (item.getItemId() == R.id.menu_sort) {
            // 【扩展 E】弹出排序方式选择
            showSortDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_category) {
            // 【扩展 B】弹出分类筛选
            showCategoryFilterDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_theme) {
            // 【扩展 C】切换阅读背景主题
            showThemeDialog();
            return true;
        } else if (item.getItemId() == R.id.menu_display) {
            // 【扩展 C】显示设置（斑马纹开关）
            showDisplaySettingsDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * 【扩展 C】显示设置：控制列表是否使用“一浅一深交替”的斑马纹背景。
     *
     * <p>斑马纹能让相邻笔记的边界更清楚，扫读时不容易串行；
     * 但也有用户更喜欢干净的纯色列表，所以做成可关闭的开关，关掉后立即恢复纯色。</p>
     */
    private void showDisplaySettingsDialog() {
        final boolean[] checked = { mZebraEnabled };
        new AlertDialog.Builder(this)
                .setTitle(R.string.display_settings)
                .setMultiChoiceItems(
                        new CharSequence[] { getString(R.string.zebra_rows) },
                        new boolean[] { mZebraEnabled },
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                                checked[0] = isChecked;
                            }
                        })
                .setPositiveButton(R.string.dialog_ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mZebraEnabled = checked[0];
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                .edit().putBoolean(KEY_ZEBRA, mZebraEnabled).apply();
                        applyTheme();
                        Toast.makeText(NotesList.this,
                                mZebraEnabled ? R.string.zebra_on : R.string.zebra_off,
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    /**
     * 【扩展 C】背景主题选择弹窗：白天模式 / 夜间模式 / 护眼模式。
     *
     * <p>选中后立即套用到当前页面（列表底色、文字色、状态栏），并持久化，
     * 之后进入的编辑页也会使用同一主题。</p>
     */
    private void showThemeDialog() {
        final int[] themes = { NoteTheme.DAY, NoteTheme.NIGHT, NoteTheme.EYE };
        final int current = NoteTheme.current(this);
        String[] labels = new String[themes.length];
        int checked = 0;
        for (int i = 0; i < themes.length; i++) {
            labels[i] = NoteTheme.name(this, themes[i]) + " · " + NoteTheme.tip(this, themes[i]);
            if (themes[i] == current) {
                checked = i;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.theme_title)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        NoteTheme.save(NotesList.this, themes[which]);
                        applyTheme();
                        Toast.makeText(NotesList.this,
                                getString(R.string.theme_changed,
                                        NoteTheme.name(NotesList.this, themes[which])),
                                Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    /**
     * 【扩展 E】排序方式选择弹窗。
     *
     * <p>选中后立即重新查询并把设置持久化，下次打开应用仍保持该排序。</p>
     */
    private void showSortDialog() {
        String[] labels = new String[SORT_LABELS.length];
        for (int i = 0; i < SORT_LABELS.length; i++) {
            labels[i] = getString(SORT_LABELS[i]);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.sort_title)
                .setSingleChoiceItems(labels, mSortIndex, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        mSortIndex = which;
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                                .edit().putInt(KEY_SORT_ORDER, which).apply();
                        requeryNotes();
                        invalidateOptionsMenu();
                        updateTitle();
                        dialog.dismiss();
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    /**
     * 【扩展 B】分类筛选弹窗：全部分类 / 未分类 / 各业务分类（带笔记数量）。
     */
    private void showCategoryFilterDialog() {
        final List<String> categories = NoteCategoryStore.loadCategories(this);
        final List<String> names = new ArrayList<String>();
        final List<String> values = new ArrayList<String>();
        names.add(getString(R.string.category_all));
        values.add(NoteCategoryStore.FILTER_ALL);
        names.add(getString(R.string.category_none)
                + "（" + NoteCategoryStore.countNotes(this, NotePad.Notes.CATEGORY_NONE) + "）");
        values.add(NotePad.Notes.CATEGORY_NONE);
        for (String category : categories) {
            names.add(category + "（" + NoteCategoryStore.countNotes(this, category) + "）");
            values.add(category);
        }

        int checked = 0;
        for (int i = 0; i < values.size(); i++) {
            if (TextUtils.equals(values.get(i), mCategoryFilter)) {
                checked = i;
                break;
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.category_list_title)
                .setSingleChoiceItems(names.toArray(new String[0]), checked,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                mCategoryFilter = values.get(which);
                                requeryNotes();
                                invalidateOptionsMenu();
                                updateTitle();
                                dialog.dismiss();
                            }
                        })
                .setPositiveButton(R.string.category_manage,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                showCategoryManageDialog();
                            }
                        })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    /**
     * 【扩展 B】分类管理：新增自定义分类、删除自定义分类。
     *
     * <p>内置分类（工作/生活/学习/想法）不可删除，避免误操作把默认结构清空。</p>
     */
    private void showCategoryManageDialog() {
        final List<String> categories = NoteCategoryStore.loadCategories(this);
        new AlertDialog.Builder(this)
                .setTitle(R.string.category_title)
                .setItems(categories.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final String category = categories.get(which);
                        if (NoteCategoryStore.isBuiltIn(category)) {
                            Toast.makeText(NotesList.this,
                                    R.string.category_builtin_cannot_delete, Toast.LENGTH_SHORT)
                                    .show();
                            return;
                        }
                        new AlertDialog.Builder(NotesList.this)
                                .setMessage(getString(R.string.category_delete) + "：" + category)
                                .setPositiveButton(R.string.category_delete,
                                        new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface d, int w) {
                                                NoteCategoryStore.removeCategory(
                                                        NotesList.this, category);
                                                Toast.makeText(NotesList.this,
                                                        getString(R.string.category_deleted,
                                                                category),
                                                        Toast.LENGTH_SHORT).show();
                                            }
                                        })
                                .setNegativeButton(R.string.dialog_cancel, null)
                                .show();
                    }
                })
                .setNeutralButton(R.string.category_new, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        promptNewCategory();
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    /**
     * 【扩展 B】输入框新建分类。
     */
    private void promptNewCategory() {
        final EditText input = new EditText(this);
        input.setHint(R.string.category_custom_hint);
        new AlertDialog.Builder(this)
                .setTitle(R.string.category_new)
                .setView(input)
                .setPositiveButton(R.string.dialog_ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        boolean added = NoteCategoryStore.addCategory(NotesList.this, name);
                        Toast.makeText(NotesList.this,
                                added ? getString(R.string.category_created, name)
                                        : getString(R.string.category_exists, name),
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    /**
     * This method is called when the user context-clicks a note in the list. NotesList registers
     * itself as the handler for context menus in its ListView (this is done in onCreate()).
     *
     * The only available options are COPY and DELETE.
     *
     * Context-click is equivalent to long-press.
     *
     * @param menu A ContexMenu object to which items should be added.
     * @param view The View for which the context menu is being constructed.
     * @param menuInfo Data associated with view.
     * @throws ClassCastException
     */
    @Override
    public void onCreateContextMenu(ContextMenu menu, View view, ContextMenuInfo menuInfo) {

        // The data from the menu item.
        AdapterView.AdapterContextMenuInfo info;

        // Tries to get the position of the item in the ListView that was long-pressed.
        try {
            // Casts the incoming data object into the type for AdapterView objects.
            info = (AdapterView.AdapterContextMenuInfo) menuInfo;
        } catch (ClassCastException e) {
            // If the menu object can't be cast, logs an error.
            Log.e(TAG, "bad menuInfo", e);
            return;
        }

        /*
         * Gets the data associated with the item at the selected position. getItem() returns
         * whatever the backing adapter of the ListView has associated with the item. In NotesList,
         * the adapter associated all of the data for a note with its list item. As a result,
         * getItem() returns that data as a Cursor.
         */
        Cursor cursor = (Cursor) getListAdapter().getItem(info.position);

        // If the cursor is empty, then for some reason the adapter can't get the data from the
        // provider, so returns null to the caller.
        if (cursor == null) {
            // For some reason the requested item isn't available, do nothing
            return;
        }

        // Inflate menu from XML resource
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_context_menu, menu);

        // Sets the menu header to be the title of the selected note.
        menu.setHeaderTitle(cursor.getString(COLUMN_INDEX_TITLE));

        // 【扩展 E】长按菜单里显示“置顶 / 取消置顶”
        int pinnedIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_PINNED);
        boolean pinned = pinnedIndex >= 0
                && cursor.getInt(pinnedIndex) == NotePad.Notes.PINNED_TRUE;
        MenuItem pinItem = menu.findItem(R.id.context_pin);
        if (pinItem != null) {
            pinItem.setTitle(pinned ? R.string.context_unpin : R.string.context_pin);
        }

        // Append to the
        // menu items for any other activities that can do stuff with it
        // as well.  This does a query on the system for any activities that
        // implement the ALTERNATIVE_ACTION for our data, adding a menu item
        // for each one that is found.
        Intent intent = new Intent(null, Uri.withAppendedPath(getIntent().getData(), 
                                        Integer.toString((int) info.id) ));
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);
    }

    /**
     * This method is called when the user selects an item from the context menu
     * (see onCreateContextMenu()). The only menu items that are actually handled are DELETE and
     * COPY. Anything else is an alternative option, for which default handling should be done.
     *
     * @param item The selected menu item
     * @return True if the menu item was DELETE, and no default processing is need, otherwise false,
     * which triggers the default handling of the item.
     * @throws ClassCastException
     */
    @Override
    public boolean onContextItemSelected(MenuItem item) {
        // The data from the menu item.
        AdapterView.AdapterContextMenuInfo info;

        /*
         * Gets the extra info from the menu item. When an note in the Notes list is long-pressed, a
         * context menu appears. The menu items for the menu automatically get the data
         * associated with the note that was long-pressed. The data comes from the provider that
         * backs the list.
         *
         * The note's data is passed to the context menu creation routine in a ContextMenuInfo
         * object.
         *
         * When one of the context menu items is clicked, the same data is passed, along with the
         * note ID, to onContextItemSelected() via the item parameter.
         */
        try {
            // Casts the data object in the item into the type for AdapterView objects.
            info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        } catch (ClassCastException e) {

            // If the object can't be cast, logs an error
            Log.e(TAG, "bad menuInfo", e);

            // Triggers default processing of the menu item.
            return false;
        }
        // Appends the selected note's ID to the URI sent with the incoming Intent.
        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), info.id);

        /*
         * Gets the menu item's ID and compares it to known actions.
         */
        int id = item.getItemId();
        if (id == R.id.context_open) {
            // Launch activity to view/edit the currently selected item
            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
            return true;
        } else if (id == R.id.context_pin) {
            // 【扩展 E】切换置顶状态：置顶笔记始终排在列表最前
            togglePinned(noteUri);
            return true;
        } else if (id == R.id.context_copy) { //BEGIN_INCLUDE(copy)
            // Gets a handle to the clipboard service.
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);

            // Copies the notes URI to the clipboard. In effect, this copies the note itself
            clipboard.setPrimaryClip(ClipData.newUri(   // new clipboard item holding a URI
                    getContentResolver(),               // resolver to retrieve URI info
                    "Note",                             // label for the clip
                    noteUri));                          // the URI

            // Returns to the caller and skips further processing.
            return true;
            //END_INCLUDE(copy)
        } else if (id == R.id.context_delete) {
            // Deletes the note from the provider by passing in a URI in note ID format.
            // Please see the introductory note about performing provider operations on the
            // UI thread.
            getContentResolver().delete(
                    noteUri,  // The URI of the provider
                    null,     // No where clause is needed, since only a single note ID is being
                    // passed in.
                    null      // No where clause is used, so no where arguments are needed.
            );

            // Returns to the caller and skips further processing.
            return true;
        }
        return super.onContextItemSelected(item);
    }

    /**
     * This method is called when the user clicks a note in the displayed list.
     *
     * This method handles incoming actions of either PICK (get data from the provider) or
     * GET_CONTENT (get or create data). If the incoming action is EDIT, this method sends a
     * new Intent to start NoteEditor.
     * @param l The ListView that contains the clicked item
     * @param v The View of the individual item
     * @param position The position of v in the displayed list
     * @param id The row ID of the clicked item
     */
    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {

        // Constructs a new URI from the incoming URI and the row ID
        Uri uri = ContentUris.withAppendedId(getIntent().getData(), id);

        // Gets the action from the incoming Intent
        String action = getIntent().getAction();

        // Handles requests for note data
        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {

            // Sets the result to return to the component that called this Activity. The
            // result contains the new URI
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {

            // Sends out an Intent to start an Activity that can handle ACTION_EDIT. The
            // Intent's data is the note ID URI. The effect is to call NoteEdit.
            startActivity(new Intent(Intent.ACTION_EDIT, uri));
        }
    }
}
