package app.voyahradio.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.os.Build;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import app.voyahradio.R;

import java.util.concurrent.CompletableFuture;

/** Owns the scene for one visible arrival and releases its frame callbacks on exit. */
@SuppressLint("ViewConstructor")
final class RadioIntro extends View {
    static final String DEBUG_PHASE = "intro_millis";
    private static final long ARTWORK_LIMIT_MS = 900L;
    private static final long FRAME_GRACE_MS = 150L;
    private static final Object TAG = new Object();
    private static final IntroPacing.Arrivals ARRIVALS = new IntroPacing.Arrivals();

    private final RadioIntroScene scene;
    private final float durationScale;
    private final float heldMillis;
    private final int background;
    private final Choreographer.FrameCallback tick = this::onFrame;
    private final Runnable timeout = this::finish;
    private final ViewTreeObserver.OnPreDrawListener firstDraw = this::beforeFirstDraw;
    private boolean artworkReady;
    private boolean submittedFirstFrame;
    private boolean finished;
    private long startedNanos;
    private float elapsedMillis;

    static CompletableFuture<RadioIntroScene.Artwork> prepare(Activity activity, boolean enabled) {
        if (!(enabled && animationScale(activity) > 0f) && heldMillis(activity) < 0f) return null;
        Resources resources = activity.getResources();
        return CompletableFuture.supplyAsync(() -> RadioIntroScene.Artwork.load(resources));
    }

    static CompletableFuture<RadioIntroScene.Artwork> onActivityStart(Activity activity, boolean enabled,
            CompletableFuture<RadioIntroScene.Artwork> artwork) {
        boolean arrived = ARRIVALS.onStart();
        float held = heldMillis(activity);
        float scale = animationScale(activity);
        if (held < 0f && (!arrived || !enabled || scale <= 0f)) return artwork;
        if (artwork == null) artwork = prepare(activity, enabled);
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (decor.findViewWithTag(TAG) == null) {
            RadioIntro intro = new RadioIntro(activity, Math.max(scale, .01f), held);
            decor.addView(intro, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            // A completed decode can already draw on the activity's first traversal.
            if (artwork.isDone() && !artwork.isCompletedExceptionally()) intro.show(artwork.getNow(null));
            else artwork.whenComplete((loaded, error) -> intro.post(() -> intro.show(loaded)));
        }
        return artwork;
    }

    static void onActivityStop(Activity activity) {
        ARRIVALS.onStop(activity.isChangingConfigurations());
        RadioIntro intro = activity.getWindow().getDecorView().findViewWithTag(TAG);
        if (intro != null) intro.finish();
    }

    static void onOwnScreenOpened() {
        ARRIVALS.handOff();
    }

    static boolean dismiss(Activity activity) {
        RadioIntro intro = activity.getWindow().getDecorView().findViewWithTag(TAG);
        return intro != null && intro.performClick();
    }

    private static float animationScale(Activity activity) {
        return ValueAnimator.areAnimatorsEnabled() ? Settings.Global.getFloat(activity.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) : 0f;
    }

    private static float heldMillis(Activity activity) {
        boolean debuggable = (activity.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        Intent intent = activity.getIntent();
        return debuggable && intent != null ? intent.getFloatExtra(DEBUG_PHASE, -1f) : -1f;
    }

    private RadioIntro(Activity activity, float durationScale, float heldMillis) {
        super(activity);
        this.durationScale = durationScale;
        this.heldMillis = heldMillis;
        scene = new RadioIntroScene(activity);
        background = activity.getColor(R.color.radio_background);
        elapsedMillis = Math.max(0f, heldMillis);
        setTag(TAG);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOutlineProvider(null);
        setTranslationZ(1_000f);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (heldMillis < 0f) postDelayed(timeout, ARTWORK_LIMIT_MS);
        if (artworkReady && heldMillis < 0f) getViewTreeObserver().addOnPreDrawListener(firstDraw);
    }

    @Override protected void onDetachedFromWindow() {
        stopCallbacks();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE && submittedFirstFrame) {
            stopCallbacks();
            post(this::finish);
        }
    }

    private void show(RadioIntroScene.Artwork artwork) {
        if (finished) return;
        if (artwork == null) {
            finish();
            return;
        }
        scene.setArtwork(artwork);
        artworkReady = true;
        if (heldMillis >= 0f) removeCallbacks(timeout);
        else if (isAttachedToWindow()) getViewTreeObserver().addOnPreDrawListener(firstDraw);
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        scene.layout(width, height);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!artworkReady) {
            canvas.drawColor(background);
            return;
        }
        scene.draw(canvas, elapsedMillis);
    }

    private boolean beforeFirstDraw() {
        if (getWindowVisibility() != VISIBLE || !isLaidOut()) return true;
        getViewTreeObserver().removeOnPreDrawListener(firstDraw);
        submittedFirstFrame = true;
        // A visible canvas recording can still be waiting for RenderThread. Start after its first buffer is submitted.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isHardwareAccelerated()) {
            getViewTreeObserver().registerFrameCommitCallback(this::firstFrameCommitted);
        } else {
            postOnAnimation(this::firstFrameCommitted);
        }
        return true;
    }

    private void firstFrameCommitted() {
        if (finished || !isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
        startedNanos = System.nanoTime();
        removeCallbacks(timeout);
        postDelayed(timeout, (long) (IntroPacing.DURATION_MS * durationScale) + FRAME_GRACE_MS);
        Choreographer.getInstance().postFrameCallback(tick);
    }

    private void onFrame(long frameTimeNanos) {
        if (finished || getWindowVisibility() != VISIBLE) return;
        elapsedMillis = Math.max(0L, frameTimeNanos - startedNanos) / 1_000_000f / durationScale;
        if (elapsedMillis >= IntroPacing.DURATION_MS) {
            finish();
            return;
        }
        invalidate();
        Choreographer.getInstance().postFrameCallback(tick);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) performClick();
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        finish();
        return true;
    }

    private void stopCallbacks() {
        Choreographer.getInstance().removeFrameCallback(tick);
        getViewTreeObserver().removeOnPreDrawListener(firstDraw);
        removeCallbacks(timeout);
    }

    private void finish() {
        if (finished) return;
        finished = true;
        stopCallbacks();
        ViewParent parent = getParent();
        if (parent instanceof ViewGroup group) group.removeView(this);
    }
}
