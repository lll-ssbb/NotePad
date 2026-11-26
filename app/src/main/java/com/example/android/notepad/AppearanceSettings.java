package com.example.android.notepad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;

/**
 * 统一管理列表与编辑页的背景配色。只修改视图颜色，不重建页面或改动笔记。
 */
final class AppearanceSettings {
    private static final String PREFERENCES_NAME = "appearance";
    private static final String KEY_PALETTE = "background_palette";

    // 顺序与 background_palettes 数组一致：默认灰、雾蓝、薄荷绿、暖米白。
    private static final int[] PAGE_COLORS = {
            Color.rgb(243, 245, 248), Color.rgb(234, 241, 251),
            Color.rgb(234, 245, 240), Color.rgb(247, 241, 229)
    };
    private static final int[] PAPER_COLORS = {
            Color.WHITE, Color.rgb(247, 250, 255),
            Color.rgb(247, 252, 249), Color.rgb(255, 252, 245)
    };

    // 加号采用与背景协调、能衬托白色图标的深色，顺序与背景配色一致。
    private static final int[] ADD_COLORS = {
            Color.rgb(37, 99, 235), Color.rgb(29, 78, 216),
            Color.rgb(4, 120, 87), Color.rgb(180, 83, 9)
    };

    private AppearanceSettings() {
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    private static int selectedPalette(Context context) {
        int selected = preferences(context).getInt(KEY_PALETTE, 0);
        return selected >= 0 && selected < PAGE_COLORS.length ? selected : 0;
    }

    /** 页面恢复可见时重新应用，确保从另一页切换配色后也能保持一致。 */
    static void apply(Activity activity) {
        int selected = selectedPalette(activity);
        View page = activity.findViewById(R.id.page_root);
        if (page != null) {
            page.setBackgroundColor(PAGE_COLORS[selected]);
        }
        FloatingAddButton add = (FloatingAddButton) activity.findViewById(R.id.floating_add);
        if (add != null) {
            add.setButtonColor(ADD_COLORS[selected]);
        }
        View paper = activity.findViewById(R.id.editor_surface);
        if (paper != null) {
            paper.setBackgroundColor(PAPER_COLORS[selected]);
        }


    }

    /** 选择后立即预览并持久保存，不会触发编辑器自动保存或丢失光标。 */
    static void showPicker(final Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.palette_title)
                .setSingleChoiceItems(R.array.background_palettes, selectedPalette(activity),
                        (dialog, which) -> {
                            preferences(activity).edit().putInt(KEY_PALETTE, which).apply();
                            apply(activity);
                            dialog.dismiss();
                        })
                .setNegativeButton(R.string.button_cancel, null)
                .show();
    }

    /** 所有删除入口使用相同提示，确认后才执行调用方提供的删除操作。 */
    static void confirmDelete(Activity activity, final Runnable onConfirm) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.delete_note_title)
                .setMessage(R.string.delete_note_message)
                .setNegativeButton(R.string.button_cancel, null)
                .setPositiveButton(R.string.menu_delete, (dialog, which) -> onConfirm.run())
                .show();
    }
}
