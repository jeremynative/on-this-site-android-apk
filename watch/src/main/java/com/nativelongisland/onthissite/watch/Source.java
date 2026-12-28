package com.nativelongisland.onthissite.watch;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.RemoteException;
import android.util.Log;
import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationText;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.MonochromaticImage;
import androidx.wear.watchface.complications.data.PlainComplicationText;
import androidx.wear.watchface.complications.data.SmallImage;
import androidx.wear.watchface.complications.data.SmallImageType;
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService;
import androidx.wear.watchface.complications.datasource.ComplicationRequest;

/** One thing for the watch face; other watch faces can show it too. */
abstract class Source extends ComplicationDataSourceService {
    /** `sample`: as it looks in the list of what can be chosen. Null: there is nothing to show. */
    abstract ComplicationData data(ComplicationType type, boolean sample);

    @Override
    public void onComplicationRequest(ComplicationRequest request, ComplicationRequestListener listener) {
        try {
            ComplicationData data = data(request.getComplicationType(), false);
            Log.d(Kept.TAG, "Asked for " + getClass().getSimpleName() + " as " + request.getComplicationType() + ": " + (data == null ? "nothing" : data.getType()));
            listener.onComplicationData(data == null ? new androidx.wear.watchface.complications.data.NoDataComplicationData() : data);
        } catch (RemoteException gone) {
            Log.w(Kept.TAG, "The watch face was gone.", gone);
        }
    }

    @Override
    public ComplicationData getPreviewData(ComplicationType type) {
        return data(type, true);
    }

    static ComplicationText text(String words) {
        return new PlainComplicationText.Builder(words).build();
    }

    /** A press opens the watch app. */
    PendingIntent open() {
        return PendingIntent.getActivity(this, 1, new Intent(this, WatchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    SmallImage picture(int drawable) {
        Drawable shape = getDrawable(drawable);
        Bitmap bitmap = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888);
        shape.setBounds(0, 0, 72, 72);
        shape.draw(new Canvas(bitmap));
        return new SmallImage.Builder(Icon.createWithBitmap(bitmap), SmallImageType.ICON).build();
    }

    MonochromaticImage mark(int drawable) {
        return new MonochromaticImage.Builder(Icon.createWithResource(this, drawable)).build();
    }

    /** The figure with its feet at the middle of the lower edge of a square. */
    static Bitmap standing(Bitmap figure, int size) {
        Bitmap square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        // (somebody in a car or a canoe is wider than tall)
        float scale = Math.min((float) size / figure.getHeight(), (float) size / figure.getWidth()), half = figure.getWidth() * scale / 2;
        new Canvas(square).drawBitmap(figure, null, new RectF(size / 2f - half, size - figure.getHeight() * scale, size / 2f + half, size), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        return square;
    }
}
