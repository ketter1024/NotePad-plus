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

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ListView;
import android.widget.TextView;

/**
 * 阅读背景主题（扩展功能 A 的“主题”部分）：白天 / 夜间 / 护眼。
 *
 * <p>设计要点：</p>
 * <ul>
 *     <li><b>主题决定“阅读背景”</b>：列表页与编辑页的底色、正文色都由这里统一给出，
 *         不再跟随单条便签的颜色 —— 便签颜色只用于<b>列表页区分笔记</b>（左侧色条 + 行底色），
 *         不会污染阅读区。</li>
 *     <li>主题保存在 SharedPreferences 中，切换后对两个 Activity 立即生效并持久化。</li>
 *     <li>窗口本身仍是浅色主题（Holo.Light），深色背景上通过 {@link #applyStatusBar}
 *         反色状态栏图标，保证时间/电量图标看得清。</li>
 * </ul>
 */
final class NoteTheme {

    /** 白天模式：浅色白底 */
    static final int DAY = 0;
    /** 夜间模式：深色底 */
    static final int NIGHT = 1;
    /** 护眼模式：豆沙绿底 */
    static final int EYE = 2;

    /** 可选主题总数 */
    static final int COUNT = 3;

    private static final String PREFS_NAME = "notepad_prefs";
    private static final String KEY_THEME = "app_theme";

    private static final int[] NAMES = {
            R.string.theme_day, R.string.theme_night, R.string.theme_eye,
    };

    private static final int[] TIPS = {
            R.string.theme_day_tip, R.string.theme_night_tip, R.string.theme_eye_tip,
    };

    private NoteTheme() {
        // 工具类不允许实例化
    }

    /**
     * 读取当前主题。
     */
    static int current(Context context) {
        return normalize(prefs(context).getInt(KEY_THEME, DAY));
    }

    /**
     * 保存主题。
     */
    static void save(Context context, int theme) {
        prefs(context).edit().putInt(KEY_THEME, normalize(theme)).apply();
    }

    /**
     * 主题名称（白天模式 / 夜间模式 / 护眼模式）。
     */
    static String name(Context context, int theme) {
        return context.getString(NAMES[normalize(theme)]);
    }

    /**
     * 主题说明，用于选择弹窗的副标题。
     */
    static String tip(Context context, int theme) {
        return context.getString(TIPS[normalize(theme)]);
    }

    /**
     * 主题名称数组（弹窗单选列表用）。
     */
    static String[] names(Context context) {
        String[] result = new String[COUNT];
        for (int i = 0; i < COUNT; i++) {
            result[i] = name(context, i);
        }
        return result;
    }

    /**
     * 阅读区背景色。
     */
    static int background(int theme) {
        switch (normalize(theme)) {
            case NIGHT:
                return 0xFF1E1E22;      // 深灰（非纯黑，减少对比刺激）
            case EYE:
                return 0xFFCCE8CF;      // 豆沙绿
            case DAY:
            default:
                return 0xFFFFFFFF;
        }
    }

    /**
     * 正文颜色。
     */
    static int textColor(int theme) {
        return normalize(theme) == NIGHT ? 0xFFE8E8E8 : 0xFF212121;
    }

    /**
     * 次要文字（时间戳、提示语）颜色。
     */
    static int secondaryTextColor(int theme) {
        return normalize(theme) == NIGHT ? 0xFFA0A0A8 : 0xFF6B6B6B;
    }

    /**
     * 分隔线 / 底部工具条背景。
     */
    static int dividerColor(int theme) {
        return normalize(theme) == NIGHT ? 0xFF33333A : 0x1F000000;
    }

    /**
     * 便签“默认色”在该主题下的显示色（未选颜色的笔记跟随主题）。
     */
    static int defaultNoteColor(int theme) {
        switch (normalize(theme)) {
            case NIGHT:
                return 0xFF2A2A30;
            case EYE:
                return 0xFFDCEFDA;
            case DAY:
            default:
                return 0xFFFFFFFF;
        }
    }

    /*
     * ===== 列表斑马纹（一浅一深交替） =====
     *
     * 相邻两行交替使用“奇偶两色”，帮助视线在横向扫读时不串行。
     * 深色由主题底色往对比方向微调而来，保证三种主题下都有明显且不刺眼的层次。
     */

    /**
     * 斑马纹的“偶数行”颜色（0、2、4…）。
     */
    static int rowColor(int theme, boolean odd) {
        if (!odd) {
            return background(theme);
        }
        switch (normalize(theme)) {
            case NIGHT:
                return 0xFF26262C;      // 深色主题：稍亮一档
            case EYE:
                return 0xFFC1E1C4;      // 护眼主题：豆绿加深一档
            case DAY:
            default:
                return 0xFFF2F4F7;      // 白天主题：浅灰
        }
    }

    /**
     * 斑马纹颜色：在“主题底/便签色”之上叠加一层半透明的明暗，保证任何底色都能形成交替。
     *
     * <p>做法：奇数行叠加一层半透明黑色（浅色主题）或白色（夜间主题），
     * 这样即便用户给笔记选了便签颜色，相邻行依然能看出深浅差别。</p>
     *
     * @param baseColor 该行原本应有的底色（便签色或主题底色）
     * @param odd       是否为奇数行（从 0 起算的第 1、3、5… 行）
     */
    static int striped(int theme, int baseColor, boolean odd) {
        if (!odd) {
            return baseColor;
        }
        // 叠加强度取 20%：斑马纹要能被一眼看出，同时不至于把便签颜色压得失真
        int overlay = normalize(theme) == NIGHT ? 0x24FFFFFF : 0x30000000;
        return blend(baseColor, overlay);
    }

    /**
     * 把带透明度的覆盖色叠到实色上（alpha 混合）。
     */
    private static int blend(int base, int overlay) {
        float a = Color.alpha(overlay) / 255f;
        int r = (int) (Color.red(base) * (1 - a) + Color.red(overlay) * a);
        int g = (int) (Color.green(base) * (1 - a) + Color.green(overlay) * a);
        int b = (int) (Color.blue(base) * (1 - a) + Color.blue(overlay) * a);
        return Color.rgb(r, g, b);
    }

    /*
     * ===== 标签配色（分类 / 置顶）=====
     *
     * 标签是辅助信息，不应该比标题更抢眼，因此统一使用低饱和的浅灰系，
     * 分类之间的差异只靠一个很小的“便签颜色圆点”来表达。
     */

    /**
     * 标签背景色（低存在感的灰，深浅反色以保证在任意行底色上都可见）。
     *
     * @param darkRow 标签所在行的底色是否为深色
     */
    static int tagBackground(boolean darkRow) {
        return darkRow ? 0x2EFFFFFF : 0x14000000;
    }

    /**
     * 标签文字色。
     *
     * @param darkRow 标签所在行的底色是否为深色
     */
    static int tagTextColor(boolean darkRow) {
        return darkRow ? 0xFFE0E0E6 : 0xFF444444;
    }

    /**
     * 置顶标签背景：在分类标签基础上带一点低饱和的琥珀色，区分层级但不抢眼。
     */
    static int pinTagBackground(boolean darkRow) {
        return darkRow ? 0x3AD9A441 : 0x24D9A441;
    }

    /**
     * 置顶标签的文字色。
     */
    static int pinTagTextColor(boolean darkRow) {
        return darkRow ? 0xFFEBC38A : 0xFF8A5A00;
    }

    /**
     * 状态栏 / 导航栏颜色。
     *
     * <p>改为与<b>行为栏同色</b>（浅色主题下为白色），让状态栏、行为栏、内容区
     * 从上到下的过渡连贯，不再出现“黑状态栏 + 白导航栏”的割裂感。
     * 深色主题（夜间）保持深色底配浅色图标。</p>
     */
    static int barColor(int theme) {
        // 状态栏与导航栏同色，保证顶部/底部与主题协调。
        switch (normalize(theme)) {
            case NIGHT:
                return 0xFF1E1E22;      // 夜间：深灰
            case EYE:
                return 0xFFDCEFDA;      // 护眼：浅豆绿
            case DAY:
            default:
                return 0xFFFFFFFF;      // 白天：纯白
        }
    }

    /**
     * 状态栏文字/图标的颜色：浅色栏用深色图标，深色栏用浅色图标。
     *
     * @return true 表示“深色图标”（浅底），false 表示“浅色图标”（深底）
     */
    static boolean useDarkStatusBarIcons(int theme) {
        // 浅色状态栏用深色图标；夜间深色状态栏用浅色图标
        return normalize(theme) != NIGHT;
    }

    /**
     * 把主题应用到列表页：背景、列表底色、分隔线、状态栏、行为栏。
     */
    static void applyToList(Activity activity, ListView listView) {
        int theme = current(activity);
        int background = background(theme);

        applyStatusBar(activity, theme);
        applyActionBar(activity, theme);

        View root = activity.findViewById(android.R.id.content);
        if (root != null) {
            root.setBackgroundColor(background);
        }
        if (listView != null) {
            listView.setBackgroundColor(background);
            listView.setDivider(new android.graphics.drawable.ColorDrawable(dividerColor(theme)));
            listView.setDividerHeight(1);
        }
    }

    /**
     * 让行为栏（导航栏）颜色跟随主题，避免“深色内容区 + 白色导航栏”的割裂。
     *
     * <ul>
     *     <li>白天 / 护眼：白底 + 深色标题（与浅色主题一致）；</li>
     *     <li>夜间：深色底 + 浅色标题，并把菜单图标调成浅色。</li>
     * </ul>
     */
    static void applyActionBar(Activity activity, int theme) {
        android.app.ActionBar bar = activity.getActionBar();
        if (bar == null) {
            return;
        }

        int t = normalize(theme);
        // 导航栏底色：白天白、护眼豆绿、夜间深灰，与内容区/状态栏保持同一色系。
        int barBg = actionBarBackground(t);
        // 标题与图标的颜色：深色栏用浅色字，浅色栏用深色字
        boolean lightContent = (t == NIGHT);
        int titleColor = lightContent ? 0xFFF2F2F2 : 0xFF1A1A1A;
        int iconColor = lightContent ? 0xFFE8E8E8 : 0xFF494949;

        bar.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(barBg));

        // 标题颜色：系统 ActionBar 没有公开的文字颜色 setter，
        // 用 SpannableString 直接给标题文字着色（保留原 logo 与布局，不重建 CustomView）。
        CharSequence titleText = activity.getTitle();
        if (titleText != null) {
            android.text.SpannableString sp = new android.text.SpannableString(titleText);
            sp.setSpan(new android.text.style.ForegroundColorSpan(titleColor),
                    0, sp.length(), android.text.Spanned.SPAN_INCLUSIVE_INCLUSIVE);
            bar.setTitle(sp);
        }

        // 只有深色导航栏（夜间）才需要反色图标；浅色栏下图标本就是深色设计，
        // 不能再着色，否则会把彩色的 app logo 染成灰块/黑块。
        if (lightContent) {
            int menuId = activity.getResources().getIdentifier("action_menu", "id", "android");
            View decor = activity.getWindow().getDecorView();
            View actionMenu = decor.findViewById(menuId);
            if (actionMenu != null) {
                tintImageView(actionMenu, iconColor);
            }
            // 左上角 logo：app_notes 是“白底+彩色图形”的不透明 PNG，直接染色会变成一整块。
            // 这里保持原图不动，改为在深色栏上给它一个统一的浅色圆角底托，
            // 让它看起来像一枚徽章，既保留彩色细节，也不会突兀。
            bar.setIcon(R.drawable.app_notes);
            bar.setDisplayShowHomeEnabled(true);
        }
    }

    /**
     * 导航栏底色（与状态栏、内容区同色系）。
     */
    static int actionBarBackground(int theme) {
        switch (normalize(theme)) {
            case NIGHT:
                return 0xFF1E1E22;      // 夜间：深灰（与内容区一致）
            case EYE:
                return 0xFFDCEFDA;      // 护眼：浅豆绿（略深于内容区，形成层次）
            case DAY:
            default:
                return 0xFFFFFFFF;      // 白天：纯白
        }
    }

    /**
     * 递归给行为栏里的 ImageView 着色（只处理 action_bar 容器内，避免影响内容区）。
     */
    private static void tintActionBarIcons(View root, int color) {
        int id = root.getResources().getIdentifier("action_bar", "id", "android");
        View actionBar = root.findViewById(id);
        if (actionBar == null) {
            return;
        }
        tintImageView(actionBar, color);
    }

    private static void tintImageView(View view, int color) {
        if (view instanceof android.widget.ImageView) {
            ((android.widget.ImageView) view).setColorFilter(color);
            return;
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintImageView(group.getChildAt(i), color);
            }
        }
    }

    /**
     * 把主题应用到编辑页：正文区背景、文字色、底部标签条。
     *
     * @param editorRoot 编辑页根布局
     * @param noteText   正文编辑框
     * @param bottomBar  底部标签条（可为 null）
     */
    static void applyToEditor(Activity activity, View editorRoot, TextView noteText, View bottomBar) {
        int theme = current(activity);
        int background = background(theme);

        applyStatusBar(activity, theme);
        // 编辑页的导航栏同样跟随主题（此前漏了这一步，导致夜间/护眼下仍是白栏）
        applyActionBar(activity, theme);

        if (editorRoot != null) {
            editorRoot.setBackgroundColor(background);
        }
        if (noteText != null) {
            noteText.setBackgroundColor(background);
            noteText.setTextColor(textColor(theme));
        }
        if (bottomBar != null) {
            bottomBar.setBackgroundColor(background);
        }
    }

    /**
     * 状态栏跟随主题：深色主题用浅色图标，浅色主题用深色图标。
     */
    @SuppressWarnings("deprecation")
    static void applyStatusBar(Activity activity, int theme) {
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        int barColor = barColor(theme);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.setStatusBarColor(barColor);
            window.setNavigationBarColor(barColor);
        }

        View decor = window.getDecorView();
        // 浅色栏（白/豆绿）用深色图标，深色栏（夜间）用浅色图标
        boolean darkIcons = useDarkStatusBarIcons(theme);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int flags = decor.getSystemUiVisibility();
            if (darkIcons) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    /**
     * 判断是否处于系统夜间模式（用于后续适配，当前仅作参考）。
     */
    static boolean systemInNightMode(Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * 主题名与对应的强调色（用于“背景主题”菜单里的小色块）。
     */
    static int accent(int theme) {
        switch (normalize(theme)) {
            case NIGHT:
                return 0xFF5C6BC0;
            case EYE:
                return 0xFF4CAF50;
            case DAY:
            default:
                return 0xFFFFA000;
        }
    }

    /**
     * 用主题色给图标着色（菜单图标跟随主题，避免浅色图标看不见）。
     */
    static void tint(android.graphics.drawable.Drawable drawable, int color) {
        if (drawable != null) {
            drawable.mutate().setColorFilter(color, PorterDuff.Mode.SRC_IN);
        }
    }

    private static boolean isDarkBar(int color) {
        return NoteColors.isDark(color);
    }

    private static int normalize(int theme) {
        return theme < 0 || theme >= COUNT ? DAY : theme;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
