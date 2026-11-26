package com.example.android.notepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/** 仅裁剪列表外框，避免首尾条目及点击高亮盖住圆角，兼容旧版系统。 */
public class RoundedListLayout extends FrameLayout {
    private final Path mClipPath = new Path();
    private final RectF mBounds = new RectF();

    public RoundedListLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        float radius = NoteCategories.dp(getContext(), 10);
        mBounds.set(0, 0, width, height);
        mClipPath.reset();
        mClipPath.addRoundRect(mBounds, radius, radius, Path.Direction.CW);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        int saved = canvas.save();
        canvas.clipPath(mClipPath);
        super.dispatchDraw(canvas);
        canvas.restoreToCount(saved);
    }
}
