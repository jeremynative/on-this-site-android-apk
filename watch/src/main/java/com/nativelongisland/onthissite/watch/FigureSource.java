package com.nativelongisland.onthissite.watch;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.PhotoImageComplicationData;
import androidx.wear.watchface.complications.data.SmallImage;
import androidx.wear.watchface.complications.data.SmallImageComplicationData;
import androidx.wear.watchface.complications.data.SmallImageType;

/** The person's own figure, as they made it in the phone's app; until there is one, the walking figure of its buttons. */
public class FigureSource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        Bitmap own = sample ? null : Kept.figure(this), figure = own == null ? walker() : own;
        boolean small = type == ComplicationType.SMALL_IMAGE;
        Icon icon = Icon.createWithBitmap(standing(figure, small ? 120 : 300));
        if (small) return new SmallImageComplicationData.Builder(new SmallImage.Builder(icon, SmallImageType.PHOTO).build(), text(getString(R.string.source_figure))).setTapAction(open()).build();
        return new PhotoImageComplicationData.Builder(icon, text(getString(R.string.source_figure))).setTapAction(open()).build();
    }

    private Bitmap walker() {
        Drawable shape = getDrawable(R.drawable.walker);
        Bitmap bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888);
        shape.setBounds(0, 0, 300, 300);
        shape.draw(new Canvas(bitmap));
        return bitmap;
    }
}
