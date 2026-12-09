package com.nativelongisland.onthissite;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Layout;
import android.text.TextPaint;
import android.widget.TextView;

/**
 * Story words on the camera view, drawn as subtitles: white letters with a slight dark outline and
 * no panel behind them, as the video draws its captions (ArStoryTrack.drawOutlined).
 */
@SuppressLint("AppCompatCustomView") // The app has no AppCompat dependency; AR uses platform views.
final class ArOutlineText extends TextView {
    ArOutlineText(Context context) {
        super(context);
        setTextColor(Color.WHITE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        Layout layout = getLayout();
        if (layout != null) {
            // The outline under the letters; TextView then draws the letters themselves (it sets
            // the paint's colour again before it draws).
            TextPaint paint = getPaint();
            Paint.Style style = paint.getStyle();
            float stroke = paint.getStrokeWidth();
            int color = paint.getColor();
            float outline = ArStoryTrack.outlineWidth(getTextSize());
            canvas.save();
            canvas.translate(getCompoundPaddingLeft(), getExtendedPaddingTop());
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(outline);
            paint.setColor(Color.argb(230, 0, 0, 0));
            paint.setShadowLayer(outline * 1.1f, 0f, outline * 0.35f, Color.argb(130, 0, 0, 0));
            layout.draw(canvas);
            paint.clearShadowLayer();
            paint.setStyle(style);
            paint.setStrokeWidth(stroke);
            paint.setColor(color);
            canvas.restore();
        }
        super.onDraw(canvas);
    }
}
