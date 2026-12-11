package com.ankush.reelflow.ui.feed;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;

public class ZoomablePlayerContainer extends FrameLayout {

    public interface GestureCallbacks {
        void onSingleTap();
        void onDoubleTapSeek(int deltaMs);
        void onHorizontalScrubPreview(int deltaMs);
        void onHorizontalScrubCommit(int deltaMs);
        void onHoldSpeedStart();
        void onHoldSpeedEnd();
    }

    private GestureCallbacks callbacks;
    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;

    private boolean touchLocked = false;
    private float currentScale = 1.0f;
    private float transX = 0f;
    private float transY = 0f;
    private float startX = 0f;
    private float startY = 0f;
    private float lastX = 0f;
    private float lastY = 0f;
    private boolean isHoldingSpeed = false;
    private boolean isHorizontalScrub = false;
    private int pendingScrubDeltaMs = 0;

    public ZoomablePlayerContainer(Context context) {
        super(context);
        init(context);
    }

    public ZoomablePlayerContainer(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                if (touchLocked) return false;
                currentScale = Math.max(1.0f, Math.min(5.0f, currentScale * detector.getScaleFactor()));
                if (currentScale <= 1.02f) {
                    currentScale = 1.0f;
                    transX = 0f;
                    transY = 0f;
                }
                applyTransform();
                return true;
            }
        });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (touchLocked) return true;
                if (callbacks != null) callbacks.onSingleTap();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (touchLocked) return true;
                if (callbacks != null) {
                    boolean rightSide = e.getX() > getWidth() * 0.5f;
                    callbacks.onDoubleTapSeek(rightSide ? 10000 : -10000);
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (touchLocked) return;
                if (!isHorizontalScrub && currentScale <= 1.05f && callbacks != null) {
                    isHoldingSpeed = true;
                    callbacks.onHoldSpeedStart();
                }
            }
        });
    }

    public void setTouchLocked(boolean locked) {
        this.touchLocked = locked;
    }

    public void setGestureCallbacks(GestureCallbacks callbacks) {
        this.callbacks = callbacks;
    }

    public void resetZoom() {
        currentScale = 1.0f;
        transX = 0f;
        transY = 0f;
        applyTransform();
    }

    private void applyTransform() {
        if (getChildCount() == 0) return;
        View target = getChildAt(0);
        target.setScaleX(currentScale);
        target.setScaleY(currentScale);
        target.setTranslationX(transX);
        target.setTranslationY(transY);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (touchLocked) return true;
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (touchLocked) return true;

        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);

        ViewParent parent = getParent();

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startX = event.getX();
                startY = event.getY();
                lastX = startX;
                lastY = startY;
                isHorizontalScrub = false;
                pendingScrubDeltaMs = 0;
                break;

            case MotionEvent.ACTION_MOVE:
                if (event.getPointerCount() == 1 && !scaleDetector.isInProgress() && !isHoldingSpeed) {
                    float dx = event.getX() - lastX;
                    float dy = event.getY() - lastY;
                    float totalDx = event.getX() - startX;
                    float totalDy = Math.abs(event.getY() - startY);

                    if (currentScale > 1.05f) {
                        if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                        transX += dx;
                        transY += dy;
                        applyTransform();
                    } else if (!isHorizontalScrub && Math.abs(totalDx) > 36f && Math.abs(totalDx) > totalDy * 1.8f) {
                        // Lock out ViewPager2 vertical swipe during a clear horizontal timeline scrub
                        isHorizontalScrub = true;
                        if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
                    }

                    if (isHorizontalScrub && callbacks != null) {
                        // Every 10px horizontally = 1 second scrub
                        pendingScrubDeltaMs = Math.round((totalDx / 10f) * 1000f);
                        callbacks.onHorizontalScrubPreview(pendingScrubDeltaMs);
                    }
                }
                lastX = event.getX();
                lastY = event.getY();
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (isHorizontalScrub && callbacks != null) {
                    callbacks.onHorizontalScrubCommit(pendingScrubDeltaMs);
                }
                isHorizontalScrub = false;
                pendingScrubDeltaMs = 0;
                if (isHoldingSpeed && callbacks != null) {
                    isHoldingSpeed = false;
                    callbacks.onHoldSpeedEnd();
                }
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                break;
        }
        return true;
    }
}
