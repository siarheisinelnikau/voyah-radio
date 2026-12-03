package app.voyahradio.ui;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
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

/** Owns the scene for one visible arrival and releases its frame callbacks on exit. */
@SuppressLint("ViewConstructor")
final class RadioIntro extends View {
    static final String DEBUG_PHASE = "intro_millis";
    private static final long FIRST_FRAME_LIMIT_MS = 900L;
    private static final long FRAME_GRACE_MS = 150L;
    private static final Object TAG = new Object();
    private static final IntroPacing.Arrivals ARRIVALS = new IntroPacing.Arrivals();

    private final ClassicIntroScene scene;
    private final float durationScale;
    private final float heldMillis;
    private final Choreographer.FrameCallback tick = this::onFrame;
    private final Runnable timeout = this::finish;
    private final Runnable begin = this::firstFrameCommitted;
    private final ViewTreeObserver.OnPreDrawListener firstDraw = this::beforeFirstDraw;
    private boolean submittedFirstFrame;
    private boolean finished;
    private long startedNanos;
    private float elapsedMillis;

    static void onActivityStart(Activity activity, boolean enabled) {
        boolean arrived = ARRIVALS.onStart();
        float held = heldMillis(activity);
        if (held < 0f && (!arrived || !enabled)) return;
        float scale = animationScale(activity);
        if (held < 0f && scale <= 0f) return;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        if (decor.findViewWithTag(TAG) != null) return;
        boolean veiled = held < 0f && decor.isAttachedToWindow()
                && !activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE);
        RadioIntro intro = new RadioIntro(activity, Math.max(scale, .01f), held, veiled);
        decor.addView(intro, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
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

    private RadioIntro(Activity activity, float durationScale, float heldMillis, boolean veiled) {
        super(activity);
        this.durationScale = durationScale;
        this.heldMillis = heldMillis;
        scene = new ClassicIntroScene(activity, veiled);
        elapsedMillis = Math.max(0f, heldMillis);
        setTag(TAG);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOutlineProvider(null);
        setTranslationZ(1_000f);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (heldMillis < 0f) {
            postDelayed(timeout, FIRST_FRAME_LIMIT_MS);
            getViewTreeObserver().addOnPreDrawListener(firstDraw);
        }
    }

    @Override protected void onDetachedFromWindow() {
        stopCallbacks();
        scene.resetContent();
        super.onDetachedFromWindow();
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility != VISIBLE && submittedFirstFrame) {
            stopCallbacks();
            post(this::finish);
        }
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        scene.layout(width, height);
        if (heldMillis >= 0f) post(() -> {
            if (!finished) scene.updateContent(heldMillis);
        });
    }

    @Override protected void onDraw(Canvas canvas) {
        scene.draw(canvas, elapsedMillis);
    }

    private boolean beforeFirstDraw() {
        if (getWindowVisibility() != VISIBLE || !isLaidOut()) return true;
        getViewTreeObserver().removeOnPreDrawListener(firstDraw);
        submittedFirstFrame = true;
        // A visible canvas recording can still be waiting for RenderThread. Start after its first buffer is submitted.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && isHardwareAccelerated()) {
            getViewTreeObserver().registerFrameCommitCallback(begin);
        } else {
            postOnAnimation(begin);
        }
        return true;
    }

    private void firstFrameCommitted() {
        if (finished || !isAttachedToWindow() || getWindowVisibility() != VISIBLE) return;
        startedNanos = System.nanoTime();
        removeCallbacks(timeout);
        postDelayed(timeout, (long) (scene.durationMillis() * durationScale) + FRAME_GRACE_MS);
        Choreographer.getInstance().postFrameCallback(tick);
    }

    private void onFrame(long frameTimeNanos) {
        if (finished || getWindowVisibility() != VISIBLE) return;
        elapsedMillis = Math.max(0L, frameTimeNanos - startedNanos) / 1_000_000f / durationScale;
        if (elapsedMillis >= scene.durationMillis()) {
            finish();
            return;
        }
        scene.updateContent(elapsedMillis);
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getViewTreeObserver().unregisterFrameCommitCallback(begin);
        }
        removeCallbacks(begin);
        removeCallbacks(timeout);
    }

    private void finish() {
        if (finished) return;
        finished = true;
        stopCallbacks();
        scene.resetContent();
        ViewParent parent = getParent();
        if (parent instanceof ViewGroup group) group.removeView(this);
    }
}
