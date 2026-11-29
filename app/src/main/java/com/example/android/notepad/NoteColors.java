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
import android.graphics.Color;

/**
 * 便签调色板（扩展功能 A：彩色便签）。
 *
 * <p><b>作用范围</b>：便签颜色只用于<b>列表页区分笔记</b>（行底色 + 左侧色条 +
 * 编辑页顶部细色条），<b>不影响阅读背景</b>。阅读背景由 {@link NoteTheme}
 * 的白天 / 夜间 / 护眼模式统一决定，两者互不干扰。</p>
 *
 * <p>数据库里只存颜色的<b>下标</b>（int）而不是 ARGB 值：体积小、便于迁移，
 * 日后调整配色时历史笔记会自动跟着变。</p>
 */
final class NoteColors {

    /** 下标 → 填充色（0 号“默认”表示跟随当前主题） */
    private static final int[] FILL_COLORS = {
            0x00000000, // 0 默认：运行时用 NoteTheme.defaultNoteColor() 动态决定
            0xFFFFF9C4, // 1 明黄
            0xFFFFE0B2, // 2 橙
            0xFFFFCDD2, // 3 粉
            0xFFE1BEE7, // 4 紫
            0xFFC8E6C9, // 5 绿
            0xFFBBDEFB, // 6 蓝
            0xFFB2EBF2, // 7 青
            0xFFD7CCC8, // 8 棕灰
            0xFFFFCCBC, // 9 珊瑚
    };

    /** 下标 → 名称资源（中文） */
    private static final int[] NAME_RES = {
            R.string.color_default,
            R.string.color_yellow,
            R.string.color_orange,
            R.string.color_pink,
            R.string.color_purple,
            R.string.color_green,
            R.string.color_blue,
            R.string.color_cyan,
            R.string.color_brown,
            R.string.color_coral,
    };

    /** 置顶角标的颜色 */
    static final int PIN_BADGE_COLOR = 0xFFFFA000;

    private NoteColors() {
        // 工具类不允许实例化
    }

    /**
     * 调色板总数。
     */
    static int count() {
        return FILL_COLORS.length;
    }

    /**
     * 取某个下标在当前主题下的填充色（0 号“默认”跟随主题底色）。
     *
     * <p>0 号“默认”不写死颜色，而是取当前主题的底色调，这样夜间模式下
     * 未设置颜色的笔记不会变成一块刺眼的白。</p>
     *
     * @param context 用于读取当前主题
     * @param index   颜色下标
     */
    static int fill(Context context, int index) {
        int normalized = normalize(index);
        if (normalized == NotePad.Notes.COLOR_DEFAULT) {
            return NoteTheme.defaultNoteColor(NoteTheme.current(context));
        }
        return FILL_COLORS[normalized];
    }

    /**
     * 取某个下标固定的填充色（不依赖主题），调色板预览用。
     */
    static int rawFill(int index) {
        return FILL_COLORS[normalize(index)];
    }

    /**
     * 取颜色名称（中文）。
     */
    static String name(Context context, int index) {
        return context.getString(NAME_RES[normalize(index)]);
    }

    /**
     * 取列表项左侧色条用的强调色：比填充色深一档，保证在浅色背景上可见。
     */
    static int accent(Context context, int index) {
        return blend(fill(context, index), Color.BLACK, 0.35f);
    }

    /**
     * 分类标签前的小圆点颜色。
     *
     * <p>标签整体是低饱和的灰，只有这个 8dp 小圆点保留便签颜色，
     * 既能表达“这条笔记在列表里是什么颜色”，又不会让标签本身变得花哨。</p>
     *
     * <p>注意：<b>所有便签颜色都要画圆点</b>，包括“默认色”。早期实现里默认色返回 0
     * 表示“不画圆点”，结果就是有的标签有圆点、有的没有，看起来像渲染出错。
     * 现在默认色也会画一个中性灰圆点，保证所有分类标签外观一致。</p>
     */
    static int dotColor(Context context, int index) {
        int normalized = normalize(index);
        if (normalized == NotePad.Notes.COLOR_DEFAULT) {
            return 0xFFB4B4B4;      // 默认色：中性灰圆点
        }
        // 圆点用比便签填充色更深一档的版本，在浅灰标签上才看得清
        return blend(rawFill(normalized), Color.BLACK, 0.25f);
    }

    /**
     * 把任意下标收敛到合法范围。
     */
    static int normalize(int index) {
        return index < 0 || index >= FILL_COLORS.length ? NotePad.Notes.COLOR_DEFAULT : index;
    }

    /**
     * 判断一个颜色是否偏暗，用来决定上面该放深色字还是浅色字。
     *
     * <p>用 W3C 的相对亮度公式（先做 sRGB 线性化再加权），比单纯的
     * 0.299R+0.587G+0.114B 更符合人眼感知：深灰（#1E1E22）判定为暗、
     * 浅黄（#FFF9C4）判定为亮，中间调的判定也更稳定。</p>
     */
    static boolean isDark(int color) {
        double r = linear(Color.red(color) / 255.0);
        double g = linear(Color.green(color) / 255.0);
        double b = linear(Color.blue(color) / 255.0);
        double luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        // 阈值 0.32：紫色（#D2B2D8，约 0.34）这类“浅但饱和”的底色仍判定为浅色，
        // 避免出现浅底白字；真正偏暗的夜间底色（约 0.02）和深棕灰会走浅字分支。
        return luminance < 0.32;
    }

    private static double linear(double channel) {
        return channel <= 0.03928
                ? channel / 12.92
                : Math.pow((channel + 0.055) / 1.055, 2.4);
    }

    private static int blend(int base, int overlay, float ratio) {
        int r = (int) (Color.red(base) * (1 - ratio) + Color.red(overlay) * ratio);
        int g = (int) (Color.green(base) * (1 - ratio) + Color.green(overlay) * ratio);
        int b = (int) (Color.blue(base) * (1 - ratio) + Color.blue(overlay) * ratio);
        return Color.rgb(r, g, b);
    }
}
