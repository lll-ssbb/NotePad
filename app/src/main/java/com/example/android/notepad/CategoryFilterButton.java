package com.example.android.notepad;

import android.content.Context;
import android.view.Gravity;
import android.widget.TextView;

/** 将左侧图标和文字作为一个整体居中，避免文字单独居中后拉大图文间隔。 */
final class CategoryFilterButton extends TextView {
    CategoryFilterButton(Context context) {
        super(context);
        setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int basePadding = NoteCategories.dp(getContext(), 4);
        // 每次测量先恢复基础内边距，防止父容器重新分配宽度时累积留白。
        setPadding(basePadding, getPaddingTop(), basePadding, getPaddingBottom());
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        float textWidth = getPaint().measureText(getText().toString());
        int extra = Math.max(0, (int) ((getMeasuredWidth() - getCompoundPaddingLeft()
                - getCompoundPaddingRight() - textWidth) / 2f));
        setPadding(basePadding + extra, getPaddingTop(),
                basePadding + extra, getPaddingBottom());
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
