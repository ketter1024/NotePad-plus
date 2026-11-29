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

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;

/**
 * “选择背景色”弹窗（扩展功能 A：彩色便签）。
 *
 * <p>调色板以 5 列宫格展示，选中项带蓝色描边；点击色块即应用并关闭。</p>
 */
final class NoteColorPicker {

    private static final int COLUMNS = 5;
    private static final int SWATCH_DP = 52;
    private static final int SELECTED_STROKE_COLOR = 0xFF1E88E5;

    /**
     * 颜色选择回调。
     */
    interface OnColorPickedListener {
        void onColorPicked(int colorIndex);
    }

    private NoteColorPicker() {
        // 工具类不允许实例化
    }

    /**
     * 弹出调色板。
     *
     * @param context  宿主 Context
     * @param selected 当前选中的颜色下标
     * @param listener 选择回调（可为 null）
     */
    static void show(Context context, int selected, final OnColorPickedListener listener) {
        final GridView grid = new GridView(context);
        int padding = dp(context, 16);
        grid.setPadding(padding, padding, padding, padding);
        grid.setNumColumns(COLUMNS);
        grid.setVerticalSpacing(dp(context, 8));
        grid.setHorizontalSpacing(dp(context, 8));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setBackgroundColor(Color.WHITE);

        final SwatchAdapter adapter = new SwatchAdapter(context, selected);
        grid.setAdapter(adapter);

        final AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.color_picker_title)
                .setView(grid)
                .setNegativeButton(R.string.dialog_cancel, null)
                .create();

        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                adapter.setSelected(position);
                if (listener != null) {
                    listener.onColorPicked(position);
                }
                dialog.dismiss();
            }
        });

        dialog.show();
    }

    /**
     * 色块适配器：每个格子是带圆角的色块，便于点击与识别。
     */
    private static final class SwatchAdapter extends BaseAdapter {

        private final Context context;
        private final int size;
        private int selected;

        SwatchAdapter(Context context, int selected) {
            this.context = context;
            this.selected = NoteColors.normalize(selected);
            this.size = dp(context, SWATCH_DP);
        }

        void setSelected(int index) {
            this.selected = NoteColors.normalize(index);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return NoteColors.count();
        }

        @Override
        public Object getItem(int position) {
            return NoteColors.name(context, position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ImageView swatch = convertView instanceof ImageView
                    ? (ImageView) convertView : new ImageView(context);
            swatch.setLayoutParams(new GridView.LayoutParams(size, size));
            swatch.setScaleType(ImageView.ScaleType.FIT_CENTER);

            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.RECTANGLE);
            drawable.setCornerRadius(dp(context, 8));
            // 0 号“默认”用当前主题的底色调做预览，其余用固定色
            drawable.setColor(position == NotePad.Notes.COLOR_DEFAULT
                    ? NoteTheme.defaultNoteColor(NoteTheme.current(context))
                    : NoteColors.rawFill(position));
            int strokeWidth = position == selected ? dp(context, 3) : dp(context, 1);
            int strokeColor;
            if (position == selected) {
                strokeColor = SELECTED_STROKE_COLOR;
            } else if (position == NotePad.Notes.COLOR_DEFAULT) {
                strokeColor = 0xFFBDBDBD;             // 默认色：浅灰描边，提示“跟随主题”
            } else {
                strokeColor = 0x22000000;
            }
            drawable.setStroke(strokeWidth, strokeColor);
            swatch.setImageDrawable(drawable);
            swatch.setContentDescription(NoteColors.name(context, position));
            return swatch;
        }
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
