package app.voyahradio.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

import app.voyahradio.R;

import static app.voyahradio.ui.IntroPacing.clamp;
import static app.voyahradio.ui.IntroPacing.ease;
import static app.voyahradio.ui.IntroPacing.lerp;
import static app.voyahradio.ui.IntroPacing.span;

/** Draws the valley, moving transmitter, and live tuning signal as independent layers. */
final class RadioIntroScene {
    record Artwork(Bitmap valley, Bitmap mast) {
        static Artwork load(Resources resources) {
            Bitmap valley = BitmapFactory.decodeResource(resources, R.drawable.intro_valley);
            Bitmap mast = BitmapFactory.decodeResource(resources, R.drawable.intro_broadcast_mast);
            if (valley == null || mast == null) return null;
            valley.prepareToDraw();
            mast.prepareToDraw();
            return new Artwork(valley, mast);
        }
    }

    private static final int DIAL_STEPS = 33;
    private static final float BEACON_Y = .061f;
    private static final float BEACON_X = .493f;
    private static final int[] METER = {2, 4, 3, 5, 9, 14, 8, 5, 8, 13, 20, 12, 7, 11, 6, 3, 5};

    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint valleyPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint captionPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path aperture = new Path();
    private final RectF valleyBounds = new RectF();
    private final RectF mastBounds = new RectF();
    private final RectF ring = new RectF();
    private final String appName;
    private final String caption;
    private final float fontScale;
    private final boolean light;
    private final int titleColor;
    private final int captionColor;
    private final int signalColor;
    private final int warmColor;
    private final int textScrim;
    private final int terrainScrim;
    private Artwork artwork;
    private Shader letteringShade;
    private Shader terrainShade;
    private Shader beacon;
    private String shownTitle;
    private String shownCaption;
    private boolean tall;
    private float width;
    private float height;
    private float unit;
    private float textLeft;
    private float textTop;
    private float titleBaseline;
    private float captionBaseline;
    private float dialY;
    private float dialWidth;
    private float beaconX;
    private float beaconY;

    RadioIntroScene(Context context) {
        appName = context.getString(R.string.app_name);
        caption = context.getString(R.string.intro_caption);
        fontScale = clamp(context.getResources().getConfiguration().fontScale - 1f) * .25f + 1f;
        light = context.getResources().getBoolean(R.bool.radio_light_theme);
        titleColor = context.getColor(R.color.radio_intro_title);
        captionColor = context.getColor(R.color.radio_intro_caption);
        signalColor = context.getColor(R.color.radio_intro_signal);
        warmColor = context.getColor(R.color.radio_intro_warm);
        textScrim = context.getColor(R.color.radio_intro_text_scrim);
        terrainScrim = context.getColor(R.color.radio_intro_terrain_scrim);
        if (light) {
            // Lift the valley out of the night grade while keeping the amber horizon and the mast's silhouette.
            valleyPaint.setColorFilter(new ColorMatrixColorFilter(new float[] {
                    .69f, 0f, 0f, 0f, 71f,
                    0f, .72f, 0f, 0f, 78f,
                    0f, 0f, .77f, 0f, 83f,
                    0f, 0f, 0f, 1f, 0f
            }));
        }
        titlePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        captionPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        beacon = new RadialGradient(0f, 0f, 1f,
                new int[] {0xffffe0b0, 0xfff7a460, 0x55e58b4f, 0x00e58b4f},
                new float[] {0f, .14f, .42f, 1f}, Shader.TileMode.CLAMP);
    }

    void setArtwork(Artwork artwork) {
        this.artwork = artwork;
    }

    void layout(int width, int height) {
        if (width <= 0 || height <= 0) return;
        this.width = width;
        this.height = height;
        tall = width < height * 1.15f;
        unit = Math.min(width, height) / 480f;
        textLeft = width * .085f;
        textTop = height * (tall ? .12f : .38f);
        float textWidth = width * (tall ? .81f : .50f);
        titlePaint.setTextSize(Math.min(50f * unit * fontScale, textWidth * .19f));
        float titleWidth = titlePaint.measureText(appName);
        if (titleWidth > textWidth) titlePaint.setTextSize(titlePaint.getTextSize() * textWidth / titleWidth);
        captionPaint.setTextSize(17f * unit * fontScale);
        shownTitle = appName;
        shownCaption = TextUtils.ellipsize(caption, captionPaint, textWidth, TextUtils.TruncateAt.END).toString();
        titleBaseline = textTop - titlePaint.ascent();
        captionBaseline = titleBaseline + 24f * unit;
        dialY = captionBaseline + 34f * unit;
        dialWidth = Math.min(textWidth * .83f, 270f * unit);
        letteringShade = tall
                ? new LinearGradient(0, 0, 0, height * .64f,
                        new int[] {alpha(textScrim, light ? .97f : .80f), alpha(textScrim, .66f), alpha(textScrim, 0f)},
                        new float[] {0f, .45f, 1f}, Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, width * .65f, 0,
                        new int[] {alpha(textScrim, light ? .98f : .87f), alpha(textScrim, .68f), alpha(textScrim, 0f)},
                        new float[] {0f, .49f, 1f}, Shader.TileMode.CLAMP);
        terrainShade = new LinearGradient(0, height * .72f, 0, height,
                alpha(terrainScrim, 0f), alpha(terrainScrim, light ? .84f : .93f), Shader.TileMode.CLAMP);
    }

    void draw(Canvas canvas, float time) {
        if (width <= 0f || height <= 0f) return;
        float approach = ease(time, 0f, IntroPacing.SIGNAL_MS + 170f);
        float broadcast = ease(time, IntroPacing.SIGNAL_MS, IntroPacing.HANDOFF_MS);
        float handoff = ease(time, IntroPacing.HANDOFF_MS, IntroPacing.DURATION_MS);
        float mastHeight = height * (tall ? .53f : .66f) * (1f + .29f * approach + .12f * broadcast + .22f * handoff);
        float mastWidth = mastHeight * artwork.mast().getWidth() / artwork.mast().getHeight();
        float center = width * (tall ? .64f - .11f * approach : .77f - .105f * approach);
        float foot = height * (tall ? .98f + .05f * approach : .91f + .09f * approach);
        mastBounds.set(center - mastWidth / 2f, foot - mastHeight, center + mastWidth / 2f, foot);
        beaconX = mastBounds.left + BEACON_X * mastWidth;
        beaconY = mastBounds.top + BEACON_Y * mastHeight;

        canvas.save();
        float revealRadius = 0f;
        if (handoff > 0f) {
            float reach = (float) Math.hypot(Math.max(beaconX, width - beaconX), Math.max(beaconY, height - beaconY));
            revealRadius = handoff * reach * 1.04f;
            aperture.rewind();
            aperture.addCircle(beaconX, beaconY, revealRadius, Path.Direction.CW);
            canvas.clipOutPath(aperture);
        }
        drawValley(canvas, approach, handoff);
        canvas.drawBitmap(artwork.mast(), null, mastBounds, image);
        shade(canvas, terrainShade);
        drawSignal(canvas, time, handoff);
        drawTuner(canvas, time, handoff);
        canvas.restore();

        if (revealRadius > 0f) {
            stroke.setStrokeWidth(2.2f * unit);
            stroke.setColor(alpha(signalColor, .58f * (1f - handoff)));
            canvas.drawCircle(beaconX, beaconY, revealRadius, stroke);
        }
    }

    private void drawValley(Canvas canvas, float approach, float handoff) {
        Bitmap valley = artwork.valley();
        float cover = Math.max(width / valley.getWidth(), height / valley.getHeight());
        float zoom = cover * (1.05f + .10f * approach + .13f * handoff);
        float wide = valley.getWidth() * zoom;
        float high = valley.getHeight() * zoom;
        float x = (width - wide) * (tall ? .61f : .48f - .09f * approach);
        float y = (height - high) * .50f;
        valleyBounds.set(x, y, x + wide, y + high);
        canvas.drawBitmap(valley, null, valleyBounds, valleyPaint);
        shade(canvas, letteringShade);
    }

    private void shade(Canvas canvas, Shader shade) {
        fill.setShader(shade);
        fill.setAlpha(255);
        canvas.drawRect(0f, 0f, width, height, fill);
        fill.setShader(null);
    }

    private void drawSignal(Canvas canvas, float time, float handoff) {
        float lock = ease(time, IntroPacing.SIGNAL_MS - 100f, IntroPacing.SIGNAL_MS + 110f);
        float flash = lock * (1f - ease(time, IntroPacing.SIGNAL_MS + 120f, IntroPacing.SIGNAL_MS + 500f));
        float radius = unit * (13f + lock * 9f + flash * 49f);
        fill.setShader(beacon);
        fill.setAlpha(Math.round((.25f + .70f * flash + .22f * lock) * (1f - handoff) * 255f));
        canvas.save();
        canvas.translate(beaconX, beaconY);
        canvas.scale(radius, radius);
        canvas.drawCircle(0f, 0f, 1f, fill);
        canvas.restore();
        fill.setShader(null);

        for (int wave = 0; wave < 3; wave++) {
            float start = IntroPacing.SIGNAL_MS - 25f + wave * 115f;
            float phase = span(time, start, start + 830f);
            if (phase <= 0f || phase >= 1f) continue;
            float reach = unit * 15f + width * .64f * phase;
            ring.set(beaconX - reach, beaconY - reach * .52f, beaconX + reach, beaconY + reach * .52f);
            float opacity = Math.min(1f, phase * 12f) * (1f - phase) * (1f - handoff);
            float sweep = 96f + 34f * phase;
            stroke.setStrokeWidth(8f * unit * (1f - phase) + unit);
            stroke.setColor(alpha(signalColor, opacity * .24f));
            arcs(canvas, sweep);
            stroke.setStrokeWidth(2f * unit);
            stroke.setColor(alpha(wave == 0 ? warmColor : signalColor, opacity * .9f));
            arcs(canvas, sweep);
        }
    }

    private void arcs(Canvas canvas, float sweep) {
        canvas.drawArc(ring, 183f - sweep / 2f, sweep, false, stroke);
        canvas.drawArc(ring, 3f - sweep / 2f, sweep, false, stroke);
    }

    private void drawTuner(Canvas canvas, float time, float handoff) {
        float opacity = 1f - handoff;
        titlePaint.setColor(alpha(titleColor, opacity));
        captionPaint.setColor(alpha(captionColor, .92f * opacity));
        canvas.drawText(shownTitle, textLeft, titleBaseline, titlePaint);
        canvas.drawText(shownCaption, textLeft, captionBaseline, captionPaint);
        float tracking = ease(time, 155f, IntroPacing.SIGNAL_MS);
        float needle = lerp(.13f, .74f, tracking);
        float meter = ease(time, IntroPacing.SIGNAL_MS, IntroPacing.SIGNAL_MS + 210f);
        float x = textLeft + dialWidth * needle;
        stroke.setStrokeWidth(unit);
        stroke.setColor(alpha(captionColor, opacity * .34f));
        canvas.drawLine(textLeft, dialY, textLeft + dialWidth, dialY, stroke);
        for (int step = 0; step < DIAL_STEPS; step++) {
            float position = step / (DIAL_STEPS - 1f);
            float tickX = textLeft + dialWidth * position;
            float lit = Math.max(0f, 1f - 9f * Math.abs(position - needle));
            stroke.setColor(alpha(signalColor, opacity * (.30f + .60f * lit)));
            canvas.drawLine(tickX, dialY, tickX, dialY + unit * (step % 4 == 0 ? 8f : 4f), stroke);
        }
        stroke.setStrokeWidth(2.5f * unit);
        stroke.setColor(alpha(warmColor, opacity * (.77f + .22f * meter)));
        canvas.drawLine(x, dialY - 12f * unit, x, dialY + 9f * unit, stroke);
        if (meter <= 0f) return;
        stroke.setColor(alpha(signalColor, opacity * meter * .64f));
        float center = dialY + 25f * unit;
        for (int band = 0; band < METER.length; band++) {
            float barX = textLeft + dialWidth * band / (METER.length - 1f);
            float oscillation = .60f + .40f * (float) Math.sin(time * .021f - band * .85f);
            float bar = unit * METER[band] * (.48f + meter * oscillation) * .59f;
            canvas.drawLine(barX, center - bar, barX, center + bar, stroke);
        }
    }

    private static int alpha(int color, float opacity) {
        return (color & 0x00ffffff) | (Math.round(Color.alpha(color) * clamp(opacity)) << 24);
    }
}
