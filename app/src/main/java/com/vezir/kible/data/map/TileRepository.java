package com.vezir.kible.data.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import com.vezir.kible.domain.model.MapLayer;
import com.vezir.kible.platform.NetworkCompat;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Two-level (heap-aware memory LRU + disk) asynchronous multi-layer tile repository.
 */
public final class TileRepository {

    public interface TileCallback {
        void onTileLoaded();
        void onTileError(boolean offlineOrTlsError);
    }

    private final Context appContext;
    private final DiskTileCache diskCache;
    private final OsmTileDownloader downloader;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<String> inFlight = new HashSet<String>();
    private final Set<String> failedKeys = new HashSet<String>();
    private final MemoryTileCache memoryCache;

    public TileRepository(Context context) {
        this.appContext = context.getApplicationContext();
        this.diskCache = new DiskTileCache(this.appContext);
        this.downloader = new OsmTileDownloader();
        this.memoryCache = new MemoryTileCache(computeMaxMemoryTiles());
    }

    private static int computeMaxMemoryTiles() {
        long maxMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L);
        if (maxMb <= 32L) return 48;
        if (maxMb <= 64L) return 80;
        return 144;
    }

    public Bitmap getCachedOnly(MapLayer layer, int zoom, int tileX, int tileY) {
        String key = makeKey(layer, zoom, tileX, tileY);
        synchronized (memoryCache) {
            Bitmap mem = memoryCache.get(key);
            if (mem != null && !mem.isRecycled()) {
                return mem;
            }
        }
        return null;
    }

    public Bitmap getTileIfCached(MapLayer layer, int zoom, int tileX, int tileY, TileCallback callback) {
        Bitmap mem = getCachedOnly(layer, zoom, tileX, tileY);
        if (mem != null) {
            return mem;
        }

        String key = makeKey(layer, zoom, tileX, tileY);
        synchronized (inFlight) {
            if (inFlight.contains(key) || failedKeys.contains(key)) {
                return null;
            }
            inFlight.add(key);
        }

        executor.execute(new TileLoadTask(this, layer, key, zoom, tileX, tileY, callback));
        return null;
    }

    public void clearMemoryFailures() {
        synchronized (inFlight) {
            failedKeys.clear();
        }
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private static String makeKey(MapLayer layer, int zoom, int tileX, int tileY) {
        return layer.id + "_" + zoom + "_" + tileX + "_" + tileY;
    }

    private static final class MemoryTileCache extends LinkedHashMap<String, Bitmap> {
        private final int maxTiles;

        MemoryTileCache(int maxTiles) {
            super(maxTiles, 0.75f, true);
            this.maxTiles = maxTiles;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
            return size() > maxTiles;
        }
    }

    private static final class TileLoadTask implements Runnable {
        private final TileRepository repo;
        private final MapLayer layer;
        private final String key;
        private final int zoom;
        private final int tileX;
        private final int tileY;
        private final TileCallback callback;

        TileLoadTask(TileRepository repo, MapLayer layer, String key, int zoom, int tileX, int tileY, TileCallback callback) {
            this.repo = repo;
            this.layer = layer;
            this.key = key;
            this.zoom = zoom;
            this.tileX = tileX;
            this.tileY = tileY;
            this.callback = callback;
        }

        @Override
        public void run() {
            try {
                byte[] bytes = repo.diskCache.get(key);
                if (bytes == null) {
                    if (!NetworkCompat.isOnline(repo.appContext) || NetworkCompat.isLegacyTlsUnsupported()) {
                        markFailed(true);
                        return;
                    }
                    bytes = repo.downloader.download(layer, zoom, tileX, tileY);
                    if (bytes != null) {
                        repo.diskCache.put(key, bytes);
                    }
                }
                if (bytes == null) {
                    markFailed(!NetworkCompat.isOnline(repo.appContext) || NetworkCompat.isLegacyTlsUnsupported());
                    return;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp != null) {
                    synchronized (repo.memoryCache) {
                        repo.memoryCache.put(key, bmp);
                    }
                    if (callback != null) {
                        repo.mainHandler.post(new TileNotifyTask(callback, false, false));
                    }
                }
            } finally {
                synchronized (repo.inFlight) {
                    repo.inFlight.remove(key);
                }
            }
        }

        private void markFailed(boolean offlineOrTls) {
            synchronized (repo.inFlight) {
                repo.failedKeys.add(key);
            }
            if (callback != null && offlineOrTls) {
                repo.mainHandler.post(new TileNotifyTask(callback, true, true));
            }
        }
    }

    private static final class TileNotifyTask implements Runnable {
        private final TileCallback callback;
        private final boolean isError;
        private final boolean offlineOrTls;

        TileNotifyTask(TileCallback callback, boolean isError, boolean offlineOrTls) {
            this.callback = callback;
            this.isError = isError;
            this.offlineOrTls = offlineOrTls;
        }

        @Override
        public void run() {
            if (isError) {
                callback.onTileError(offlineOrTls);
            } else {
                callback.onTileLoaded();
            }
        }
    }
}
