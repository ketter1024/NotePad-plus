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

import android.text.format.DateUtils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * 笔记时间戳的格式化工具。
 *
 * <p>列表中的时间戳分两种情况显示：</p>
 * <ul>
 *     <li><b>相对时间</b>：一周以内显示 “5分钟前 / 2小时前 / 3天前”（随系统语言本地化）；</li>
 *     <li><b>绝对时间</b>：一周以前显示 “05-20 14:03”（同年）或 “2023-12-01 09:30”（跨年），便于检索旧笔记。</li>
 * </ul>
 *
 * <p>SimpleDateFormat 不是线程安全的，因此这里按线程各持有一份实例（ThreadLocal）。</p>
 */
final class NoteTimeUtils {

    /** 相对时间的判定界限：一周（毫秒）。超过该界限改用绝对时间。 */
    private static final long RELATIVE_TIME_LIMIT = DateUtils.WEEK_IN_MILLIS;

    /** 一分钟以内的统一显示文案 */
    private static final String JUST_NOW = "刚刚";

    private static final ThreadLocal<SimpleDateFormat> FORMAT_MONTH_DAY =
            threadLocal("MM-dd HH:mm");

    private static final ThreadLocal<SimpleDateFormat> FORMAT_FULL_DATE =
            threadLocal("yyyy-MM-dd HH:mm");

    private NoteTimeUtils() {
        // 工具类不允许实例化
    }

    /**
     * 把数据库中的毫秒时间戳格式化为列表中展示的文本。
     *
     * @param millis 时间戳（毫秒）；小于等于 0 表示时间未知
     * @return 可直接放入 TextView 的字符串，永不为 null
     */
    static String formatForList(long millis) {
        if (millis <= 0) {
            return "";
        }
        long now = System.currentTimeMillis();
        // 防止设备时间被回拨后出现“前年”之类的怪值
        long safeMillis = Math.min(millis, now);
        if (now - safeMillis < DateUtils.MINUTE_IN_MILLIS) {
            // 一分钟内显示“刚刚”，比 “0 minutes ago” 更自然
            return JUST_NOW;
        }
        if (now - safeMillis < RELATIVE_TIME_LIMIT) {
            // 一周以内显示中文相对时间。
            // 注意：DateUtils.getRelativeTimeSpanString 的文案跟随<b>系统语言</b>，
            // 模拟器/设备是英文系统时会显示 “22 minutes ago”，与全中文界面不统一，
            // 因此这里自行拼装：N分钟前 / N小时前 / N天前 / 昨天。
            return relativeText(now - safeMillis);
        }
        SimpleDateFormat formatter = isSameYear(safeMillis, now)
                ? FORMAT_MONTH_DAY.get()
                : FORMAT_FULL_DATE.get();
        return formatter.format(new Date(safeMillis));
    }

    /**
     * 把“距今毫秒数”转换为中文相对时间文本。
     *
     * @param diff 距今的毫秒数（>= 0）
     */
    private static String relativeText(long diff) {
        long minutes = diff / DateUtils.MINUTE_IN_MILLIS;
        long hours = diff / DateUtils.HOUR_IN_MILLIS;
        long days = diff / DateUtils.DAY_IN_MILLIS;

        if (minutes < 60) {
            return minutes + " 分钟前";
        }
        if (hours < 24) {
            return hours + " 小时前";
        }
        if (days == 1) {
            return "昨天";
        }
        return days + " 天前";
    }

    /**
     * 格式化为完整的“年-月-日 时:分”字符串，用于需要精确时间的场景。
     */
    static String formatFull(long millis) {
        return millis <= 0 ? "" : FORMAT_FULL_DATE.get().format(new Date(millis));
    }

    private static boolean isSameYear(long a, long b) {
        Calendar ca = Calendar.getInstance();
        Calendar cb = Calendar.getInstance();
        ca.setTimeInMillis(a);
        cb.setTimeInMillis(b);
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR);
    }

    private static ThreadLocal<SimpleDateFormat> threadLocal(final String pattern) {
        return new ThreadLocal<SimpleDateFormat>() {
            @Override
            protected SimpleDateFormat initialValue() {
                return new SimpleDateFormat(pattern, Locale.getDefault());
            }
        };
    }
}
