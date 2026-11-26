package com.example.android.notepad;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/** 按控件实际宽度自动换行，适配窄屏、横屏和系统大字体。 */
public class CategoryFlowLayout extends ViewGroup {
    public CategoryFlowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int gap = NoteCategories.dp(getContext(), 8);
        int used = 0;
        int rowHeight = 0;
        int height = getPaddingTop() + getPaddingBottom();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            child.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            if (used > 0 && used + child.getMeasuredWidth() > available) {
                height += rowHeight + gap;
                used = 0;
                rowHeight = 0;
            }
            used += child.getMeasuredWidth() + gap;
            rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
        }
        setMeasuredDimension(resolveSize(width, widthMeasureSpec),
                resolveSize(height + rowHeight, heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int gap = NoteCategories.dp(getContext(), 8);
        int x = getPaddingLeft();
        int y = getPaddingTop();
        int rowHeight = 0;
        int limit = right - left - getPaddingRight();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }
            int width = child.getMeasuredWidth();
            int height = child.getMeasuredHeight();
            if (x > getPaddingLeft() && x + width > limit) {
                x = getPaddingLeft();
                y += rowHeight + gap;
                rowHeight = 0;
            }
            child.layout(x, y, x + width, y + height);
            x += width + gap;
            rowHeight = Math.max(rowHeight, height);
        }
    }
}
