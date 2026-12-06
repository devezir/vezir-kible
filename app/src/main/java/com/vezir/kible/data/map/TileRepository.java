package com.vezir.kible.data.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Two-level (memory LRU + disk) asynchronous OSM tile repository.
 */
public final class TileRepository {

    public interface TileCallback {
        void onTileLoaded();
    }

    private static final int MAX_MEMORY_TILES = 64;

    private final DiskTileCache diskCache;
    private final OsmTileDownloader downloader;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<String> inFlight = new HashSet<String>();
    private final Set<String> failedKeys = new HashSet<String>();
    private final MemoryTileCache memoryCache = new MemoryTileCache();

    public TileRepository(Context context) {
        this.diskCache = new DiskTileCache(context);
        this.downloader = new OsmTileDownloader();
    }

    public Bitmap getTileIfCached(int zoom, int tileX, int tileY, TileCallback callback) {
        String key = zoom + "_" + tileX + "_" + tileY;
        synchronized (memoryCache) {
            Bitmap mem = memoryCache.get(key);
            if (mem != null && !mem.isRecycled()) {
                return mem;
            }
        }

        synchronized (inFlight) {
            if (inFlight.contains(key) || failedKeys.contains(key)) {
                return null;
            }
            inFlight.add(key);
        }

        executor.execute(new TileLoadTask(this, key, zoom, tileX, tileY, callback));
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

    private static final class MemoryTileCache extends LinkedHashMap<String, Bitmap> {
        MemoryTileCache() {
            super(MAX_MEMORY_TILES, 0.75f, true);
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bitmap> eldest) {
            return size() > MAX_MEMORY_TILES;
        }
    }

    private static final class TileLoadTask implements Runnable {
        private final TileRepository repo;
        private final String key;
        private final int zoom;
        private final int tileX;
        private final int tileY;
        private final TileCallback callback;

        TileLoadTask(TileRepository repo, String key, int zoom, int tileX, int tileY, TileCallback callback) {
            this.repo = repo;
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
                    bytes = repo.downloader.download(zoom, tileX, tileY);
                    if (bytes != null) {
                        repo.diskCache.put(key, bytes);
                    }
                }
                if (bytes == null) {
                    synchronized (repo.inFlight) {
                        repo.failedKeys.add(key);
                    }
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
                        repo.mainHandler.post(new TileNotifyTask(callback));
                    }
                }
            } finally {
                synchronized (repo.inFlight) {
                    repo.inFlight.remove(key);
                }
            }
        }
    }

    private static final class TileNotifyTask implements Runnable {
        private final TileCallback callback;

        TileNotifyTask(TileCallback callback) {
            this.callback = callback;
        }

        @Override
        public void run() {
            callback.onTileLoaded();
        }
    }
}
