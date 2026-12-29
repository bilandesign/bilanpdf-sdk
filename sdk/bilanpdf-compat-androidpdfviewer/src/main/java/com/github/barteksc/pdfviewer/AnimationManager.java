package com.github.barteksc.pdfviewer;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.PointF;
import android.view.animation.DecelerateInterpolator;

/**
 * Legacy AndroidPdfViewer animation helper kept for package-level
 * compatibility. It drives the compatibility PDFView through its public
 * offset/zoom methods.
 */
class AnimationManager {

    private final PDFView pdfView;
    private ValueAnimator animation;
    private boolean flinging = false;

    public AnimationManager(PDFView pdfView) {
        this.pdfView = pdfView;
    }

    public void startXAnimation(float xFrom, float xTo) {
        stopAll();
        animation = ValueAnimator.ofFloat(xFrom, xTo);
        animation.setInterpolator(new DecelerateInterpolator());
        animation.setDuration(400);
        animation.addUpdateListener(animator -> pdfView.moveTo(
                (Float) animator.getAnimatedValue(),
                pdfView.getCurrentYOffset()
        ));
        animation.start();
    }

    public void startYAnimation(float yFrom, float yTo) {
        stopAll();
        animation = ValueAnimator.ofFloat(yFrom, yTo);
        animation.setInterpolator(new DecelerateInterpolator());
        animation.setDuration(400);
        animation.addUpdateListener(animator -> pdfView.moveTo(
                pdfView.getCurrentXOffset(),
                (Float) animator.getAnimatedValue()
        ));
        animation.start();
    }

    public void startZoomAnimation(float centerX, float centerY, float zoomFrom, float zoomTo) {
        stopAll();
        animation = ValueAnimator.ofFloat(zoomFrom, zoomTo);
        animation.setInterpolator(new DecelerateInterpolator());
        animation.setDuration(400);
        animation.addUpdateListener(animator -> pdfView.zoomCenteredTo(
                (Float) animator.getAnimatedValue(),
                new PointF(centerX, centerY)
        ));
        animation.start();
    }

    public void startFlingAnimation(
            int startX,
            int startY,
            int velocityX,
            int velocityY,
            int minX,
            int maxX,
            int minY,
            int maxY
    ) {
        stopAll();
        flinging = true;
        final float targetX = Math.max(minX, Math.min(maxX, startX + velocityX * 0.25f));
        final float targetY = Math.max(minY, Math.min(maxY, startY + velocityY * 0.25f));
        animation = ValueAnimator.ofFloat(0f, 1f);
        animation.setDuration(400);
        animation.addUpdateListener(animator -> {
            float t = (Float) animator.getAnimatedValue();
            pdfView.moveTo(
                    startX + (targetX - startX) * t,
                    startY + (targetY - startY) * t
            );
        });
        animation.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animator) {
                flinging = false;
            }
        });
        animation.start();
    }

    public void startPageFlingAnimation(float targetOffset) {
        if (pdfView.isSwipeVertical()) {
            startYAnimation(pdfView.getCurrentYOffset(), targetOffset);
        } else {
            startXAnimation(pdfView.getCurrentXOffset(), targetOffset);
        }
    }

    public void stopAll() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
    }

    public void stopFling() {
        flinging = false;
        stopAll();
    }

    public boolean isFlinging() {
        return flinging;
    }
}
