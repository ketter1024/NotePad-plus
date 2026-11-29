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
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.widget.TextView;

/**
 * 列表项小标签的统一渲染（分类标签 / 置顶标签）。
 *
 * <p>设计目标：标签是辅助信息，视觉上要“退一步”——</p>
 * <ul>
 *     <li>统一的圆角形状（{@code drawable/tag_background.xml}）；</li>
 *     <li>低饱和的浅灰底 + 深灰字，不再使用花哨的彩色；</li>
 *     <li>分类之间的差异只用一个 8dp 的“便签颜色圆点”表达。</li>
 * </ul>
 */
final class NoteBadge {

    private NoteBadge() {
        // 工具类不允许实例化
    }

    /**
     * 渲染分类标签。
     *
     * <p>标签的深浅<b>跟随所在行的背景</b>而不是只看主题：夜间模式下如果某条笔记
     * 选的是浅色便签，标签仍要按“浅底”渲染（浅灰底 + 深字），否则会看不清。</p>
     *
     * @param label    目标 TextView
     * @param darkRow  该行底色是否为深色
     * @param name     分类名
     * @param dotColor 便签颜色（用于标签前的小圆点），可传 0 表示不显示
     */
    static void renderCategory(TextView label, boolean darkRow, String name, int dotColor) {
        if (label == null) {
            return;
        }
        label.setText(name);
        label.setTextColor(NoteTheme.tagTextColor(darkRow));
        tintBackground(label, NoteTheme.tagBackground(darkRow));

        // 小圆点：所有分类标签都画，保证外观统一（默认色为中性灰）
        Drawable dot = label.getContext().getResources()
                .getDrawable(R.drawable.tag_dot).mutate();
        NoteTheme.tint(dot, dotColor);
        int size = dp(label.getContext(), 7);
        dot.setBounds(0, 0, size, size);
        label.setCompoundDrawables(dot, null, null, null);
        label.setCompoundDrawablePadding(dp(label.getContext(), 4));
        label.setVisibility(View.VISIBLE);
    }

    /**
     * 渲染置顶标签（同样按所在行深浅决定颜色）。
     */
    static void renderPin(TextView badge, boolean darkRow) {
        if (badge == null) {
            return;
        }
        badge.setTextColor(NoteTheme.pinTagTextColor(darkRow));
        tintBackground(badge, NoteTheme.pinTagBackground(darkRow));
        badge.setVisibility(View.VISIBLE);
    }

    /**
     * 隐藏标签。
     */
    static void hide(TextView badge) {
        if (badge != null) {
            badge.setVisibility(View.GONE);
        }
    }

    /**
     * 给标签的圆角背景上色。
     *
     * <p>用 tintList 而不是直接换 drawable，这样多个列表项可以共享同一个
     * {@code tag_background.xml}，只有颜色不同。</p>
     */
    private static void tintBackground(TextView view, int color) {
        view.setBackgroundTintList(android.content.res.ColorStateList.valueOf(color));
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
