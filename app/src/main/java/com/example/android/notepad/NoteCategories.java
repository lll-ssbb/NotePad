package com.example.android.notepad;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 固定分类的名称、图标和控件样式，列表与编辑器共用同一套编号。 */
final class NoteCategories {
    static final int ALL = -1;
    static final String EXTRA_CATEGORY = "note_category";
    private static final int[] LABELS = {
            R.string.category_none, R.string.category_study,
            R.string.category_work, R.string.category_life
    };
    private static final int[] ICONS = {
            R.drawable.category_none, R.drawable.category_study,
            R.drawable.category_work, R.drawable.category_life
    };

    private NoteCategories() {
    }

    static int normalize(int category) {
        return category >= 0 && category < LABELS.length ? category : 0;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** 设置图标的显示尺寸，列表复用时始终覆盖名称和图标，避免串行显示。 */
    static void bind(TextView view, int category) {
        boolean all = category == ALL;
        int value = normalize(category);
        view.setText(all ? R.string.category_all : LABELS[value]);
        Drawable icon = view.getResources().getDrawable(all ? R.drawable.category_all : ICONS[value]);
        int size = dp(view.getContext(), 20);
        icon.setBounds(0, 0, size, size);
        view.setCompoundDrawables(icon, null, null, null);
        view.setCompoundDrawablePadding(dp(view.getContext(), 6));
    }

    /** 横向筛选按钮使用明确的选中底色与描边，名称和图标均可点击。 */
    static void populateFilters(ViewGroup container, int selected, OnCategorySelected listener) {
        container.removeAllViews();
        Context context = container.getContext();
        for (int category = ALL; category < LABELS.length; category++) {
            final int value = category;
            TextView button = new CategoryFilterButton(context);
            bind(button, value);
            button.setTextSize(12);
            button.setTextColor(Color.rgb(30, 41, 59));
            button.setPadding(dp(context, 4), 0, dp(context, 4), 0);
            // 筛选栏使用更小的图标；编辑器和条目里的分类图标不受影响。
            Drawable icon = button.getCompoundDrawables()[0];
            icon.setBounds(0, 0, dp(context, 16), dp(context, 16));
            button.setCompoundDrawables(icon, null, null, null);
            button.setCompoundDrawablePadding(dp(context, 3));
            button.setSingleLine(true);
            button.setSelected(value == selected);
            button.setFocusable(true);
            GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(dp(context, 12));
            background.setColor(value == selected ? Color.rgb(219, 234, 254) : Color.WHITE);
            background.setStroke(dp(context, 1), value == selected
                    ? Color.rgb(37, 99, 235) : Color.rgb(226, 232, 240));
            button.setBackgroundDrawable(background);
            // 压缩分类栏高度，仍保留完整名称和图标。
            button.setMinHeight(dp(context, 40));
            ViewGroup.LayoutParams params = new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            container.addView(button, params);
            button.setOnClickListener(view -> listener.onSelected(value));
        }
    }

    static ArrayAdapter<Integer> spinnerAdapter(Context context) {
        return new ArrayAdapter<Integer>(context, android.R.layout.simple_spinner_item,
                new Integer[] { 0, 1, 2, 3 }) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                bind(view, position);
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, convertView, parent);
                bind(view, position);
                view.setGravity(Gravity.CENTER_VERTICAL);
                view.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
                view.setMinHeight(dp(context, 48));
                return view;
            }
        };
    }

    interface OnCategorySelected {
        void onSelected(int category);
    }
}
