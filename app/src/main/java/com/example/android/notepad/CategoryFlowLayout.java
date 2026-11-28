package com.example.android.notepad;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** 分类按钮固定排成一行；空间不足时按内容宽度同比收缩，避免末项超出屏幕。 */
public class CategoryFlowLayout extends ViewGroup {
    public CategoryFlowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int available = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        int count = getChildCount();
        int gap = NoteCategories.dp(getContext(), 4);
        int total = 0;
        int[] desiredWidths = new int[count];
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child instanceof TextView) {
                ((TextView) child).setTextScaleX(1f);
            }
            child.measure(MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            desiredWidths[i] = child.getMeasuredWidth();
            total += desiredWidths[i];
        }
        int contentWidth = Math.max(0, available - gap * Math.max(0, count - 1));
        int assigned = 0;
        int height = 0;
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            // 末项吸收像素取整误差，保证所有按钮都在可用宽度以内。
            int childWidth = i == count - 1
                    ? contentWidth - assigned
                    : total == 0 ? 0 : (int) ((long) contentWidth * desiredWidths[i] / total);
            assigned += childWidth;
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                int textSpace = Math.max(1, childWidth - text.getCompoundPaddingLeft()
                        - text.getCompoundPaddingRight());
                float textWidth = text.getPaint().measureText(text.getText().toString());
                text.setTextScaleX(Math.min(1f, textSpace / Math.max(1f, textWidth)));
            }
            child.measure(MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            height = Math.max(height, child.getMeasuredHeight());
        }
        setMeasuredDimension(resolveSize(width, widthMeasureSpec),
                resolveSize(height + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int x = getPaddingLeft();
        int gap = NoteCategories.dp(getContext(), 4);
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.layout(x, getPaddingTop(), x + child.getMeasuredWidth(),
                    getPaddingTop() + child.getMeasuredHeight());
            x += child.getMeasuredWidth() + gap;
        }
    }
}
