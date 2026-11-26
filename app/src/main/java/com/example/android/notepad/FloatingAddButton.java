package com.example.android.notepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** 固定位置的新增按钮；直接绘制圆形与加号，低版本无需依赖矢量资源。 */
public class FloatingAddButton extends View {
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int mButtonColor = Color.rgb(37, 99, 235);

    public FloatingAddButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    public void setButtonColor(int color) {
        mButtonColor = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(cx, cy) - 4 * density;
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(mButtonColor);
        mPaint.setAlpha(isPressed() ? 210 : 255);
        mPaint.setShadowLayer(3 * density, 0, 2 * density, 0x30000000);
        canvas.drawCircle(cx, cy, radius, mPaint);
        mPaint.clearShadowLayer();
        mPaint.setAlpha(255);
        mPaint.setColor(Color.WHITE);
        mPaint.setStrokeWidth(2.5f * density);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        float half = 10 * density;
        canvas.drawLine(cx - half, cy, cx + half, cy, mPaint);
        canvas.drawLine(cx, cy - half, cx, cy + half, mPaint);
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }
}
