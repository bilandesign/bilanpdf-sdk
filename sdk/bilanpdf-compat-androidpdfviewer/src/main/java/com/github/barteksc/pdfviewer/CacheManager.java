package com.github.barteksc.pdfviewer;

import android.graphics.RectF;

import com.github.barteksc.pdfviewer.model.PagePart;
import com.github.barteksc.pdfviewer.util.Constants;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Legacy AndroidPdfViewer page-part cache kept for package-level compatibility.
 * The compatibility viewer uses its own LRU bitmap cache in BilanPdfPageView.
 */
class CacheManager {

    private final PriorityQueue<PagePart> passiveCache;
    private final PriorityQueue<PagePart> activeCache;
    private final List<PagePart> thumbnails;
    private final Object passiveActiveLock = new Object();
    private final PagePartComparator orderComparator = new PagePartComparator();

    public CacheManager() {
        int cacheSize = Math.max(1, Constants.Cache.CACHE_SIZE);
        activeCache = new PriorityQueue<>(cacheSize, orderComparator);
        passiveCache = new PriorityQueue<>(cacheSize, orderComparator);
        thumbnails = new ArrayList<>();
    }

    public void cachePart(PagePart part) {
        synchronized (passiveActiveLock) {
            makeAFreeSpace();
            activeCache.offer(part);
        }
    }

    public void makeANewSet() {
        synchronized (passiveActiveLock) {
            passiveCache.addAll(activeCache);
            activeCache.clear();
        }
    }

    private void makeAFreeSpace() {
        synchronized (passiveActiveLock) {
            while ((activeCache.size() + passiveCache.size()) >= Constants.Cache.CACHE_SIZE
                    && !passiveCache.isEmpty()) {
                PagePart part = passiveCache.poll();
                if (part != null && part.getRenderedBitmap() != null
                        && !part.getRenderedBitmap().isRecycled()) {
                    part.getRenderedBitmap().recycle();
                }
            }
            while ((activeCache.size() + passiveCache.size()) >= Constants.Cache.CACHE_SIZE
                    && !activeCache.isEmpty()) {
                PagePart part = activeCache.poll();
                if (part != null && part.getRenderedBitmap() != null
                        && !part.getRenderedBitmap().isRecycled()) {
                    part.getRenderedBitmap().recycle();
                }
            }
        }
    }

    public void cacheThumbnail(PagePart part) {
        synchronized (thumbnails) {
            while (thumbnails.size() >= Constants.Cache.THUMBNAILS_CACHE_SIZE) {
                thumbnails.remove(0);
            }
            thumbnails.add(part);
        }
    }

    public boolean upPartIfContained(int page, RectF pageRelativeBounds, int toOrder) {
        PagePart fakePart = new PagePart(page, null, pageRelativeBounds, false, 0);
        synchronized (passiveActiveLock) {
            PagePart found = null;
            for (PagePart part : passiveCache) {
                if (part.equals(fakePart)) {
                    found = part;
                    break;
                }
            }
            if (found != null) {
                found.setCacheOrder(toOrder);
                passiveCache.remove(found);
                activeCache.offer(found);
                return true;
            }
        }
        return false;
    }

    public boolean containsThumbnail(int page, RectF pageRelativeBounds) {
        PagePart fakePart = new PagePart(page, null, pageRelativeBounds, true, 0);
        synchronized (thumbnails) {
            for (PagePart part : thumbnails) {
                if (part.equals(fakePart)) {
                    return true;
                }
            }
        }
        return false;
    }

    public List<PagePart> getPageParts() {
        synchronized (passiveActiveLock) {
            List<PagePart> parts = new ArrayList<>(passiveCache);
            parts.addAll(activeCache);
            return parts;
        }
    }

    public List<PagePart> getThumbnails() {
        synchronized (thumbnails) {
            return new ArrayList<>(thumbnails);
        }
    }

    public void recycle() {
        for (PagePart part : getPageParts()) {
            if (part.getRenderedBitmap() != null && !part.getRenderedBitmap().isRecycled()) {
                part.getRenderedBitmap().recycle();
            }
        }
        for (PagePart part : getThumbnails()) {
            if (part.getRenderedBitmap() != null && !part.getRenderedBitmap().isRecycled()) {
                part.getRenderedBitmap().recycle();
            }
        }
        synchronized (passiveActiveLock) {
            passiveCache.clear();
            activeCache.clear();
        }
        synchronized (thumbnails) {
            thumbnails.clear();
        }
    }

    public int compare(PagePart part1, PagePart part2) {
        return Integer.compare(part1.getCacheOrder(), part2.getCacheOrder());
    }

    private class PagePartComparator implements Comparator<PagePart> {
        @Override
        public int compare(PagePart part1, PagePart part2) {
            return CacheManager.this.compare(part1, part2);
        }
    }
}
