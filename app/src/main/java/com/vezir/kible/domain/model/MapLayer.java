package com.vezir.kible.domain.model;

/**
 * Supported zero-dependency, API-key-free raster tile map layers.
 */
public final class MapLayer {

    public static final MapLayer OSM_STANDARD = new MapLayer(
            "osm",
            "https://tile.openstreetmap.org/%d/%d/%d.png",
            false,
            19,
            "© OpenStreetMap",
            "https://www.openstreetmap.org/copyright"
    );

    public static final MapLayer ESRI_SATELLITE = new MapLayer(
            "esri",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/%d/%d/%d",
            true,
            18,
            "© Esri",
            "https://www.esri.com"
    );

    public static final MapLayer CARTO_DARK = new MapLayer(
            "carto_dark",
            "https://basemaps.cartocdn.com/dark_all/%d/%d/%d.png",
            false,
            19,
            "© CARTO, © OpenStreetMap",
            "https://carto.com/attributions"
    );

    public static final MapLayer CARTO_LIGHT = new MapLayer(
            "carto_light",
            "https://basemaps.cartocdn.com/light_all/%d/%d/%d.png",
            false,
            19,
            "© CARTO, © OpenStreetMap",
            "https://carto.com/attributions"
    );

    public static final MapLayer[] ALL = {
            OSM_STANDARD,
            ESRI_SATELLITE,
            CARTO_DARK,
            CARTO_LIGHT
    };

    public final String id;
    public final String urlTemplate;
    public final boolean yxOrder;
    public final int maxNativeZoom;
    public final String attributionText;
    public final String attributionUrl;

    private MapLayer(
            String id,
            String urlTemplate,
            boolean yxOrder,
            int maxNativeZoom,
            String attributionText,
            String attributionUrl) {
        this.id = id;
        this.urlTemplate = urlTemplate;
        this.yxOrder = yxOrder;
        this.maxNativeZoom = maxNativeZoom;
        this.attributionText = attributionText;
        this.attributionUrl = attributionUrl;
    }

    public String formatUrl(int zoom, int tileX, int tileY) {
        if (yxOrder) {
            return String.format(java.util.Locale.US, urlTemplate, zoom, tileY, tileX);
        }
        return String.format(java.util.Locale.US, urlTemplate, zoom, tileX, tileY);
    }

    public static MapLayer fromId(String id) {
        if (id == null) return OSM_STANDARD;
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].id.equals(id)) {
                return ALL[i];
            }
        }
        return OSM_STANDARD;
    }
}
