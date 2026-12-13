package com.vezir.kible.domain.model;

/**
 * Supported zero-dependency, API-key-free raster tile map layers.
 */
public final class MapLayer {

    public static final MapLayer OSM_STANDARD = new MapLayer(
            "osm",
            "https://tile.openstreetmap.org/%d/%d/%d.png",
            false,
            false,
            19,
            "© OpenStreetMap",
            "https://www.openstreetmap.org/copyright"
    );

    public static final MapLayer OSM_DARK = new MapLayer(
            "osm_dark",
            "https://tile.openstreetmap.org/%d/%d/%d.png",
            false,
            true,
            19,
            "© OpenStreetMap",
            "https://www.openstreetmap.org/copyright"
    );

    public static final MapLayer ESRI_SATELLITE = new MapLayer(
            "esri_sat",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/%d/%d/%d",
            true,
            false,
            18,
            "© Esri",
            "https://www.esri.com"
    );

    public static final MapLayer ESRI_STREET = new MapLayer(
            "esri_street",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/%d/%d/%d",
            true,
            false,
            18,
            "© Esri",
            "https://www.esri.com"
    );

    public static final MapLayer ESRI_TOPO = new MapLayer(
            "esri_topo",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/%d/%d/%d",
            true,
            false,
            18,
            "© Esri",
            "https://www.esri.com"
    );

    public static final MapLayer OPEN_TOPO = new MapLayer(
            "opentopo",
            "https://tile.opentopomap.org/%d/%d/%d.png",
            false,
            false,
            17,
            "© OpenTopoMap",
            "https://opentopomap.org"
    );

    public static final MapLayer ESRI_LIGHT_GRAY = new MapLayer(
            "esri_light",
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Light_Gray_Base/MapServer/tile/%d/%d/%d",
            true,
            false,
            16,
            "© Esri",
            "https://www.esri.com"
    );

    public static final MapLayer ESRI_DARK_GRAY = new MapLayer(
            "esri_dark",
            "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/%d/%d/%d",
            true,
            false,
            16,
            "© Esri",
            "https://www.esri.com"
    );

    public static final MapLayer[] ALL = {
            OSM_STANDARD,
            OSM_DARK,
            ESRI_SATELLITE,
            ESRI_STREET,
            ESRI_TOPO,
            OPEN_TOPO,
            ESRI_LIGHT_GRAY,
            ESRI_DARK_GRAY
    };

    public final String id;
    public final String urlTemplate;
    public final boolean yxOrder;
    public final boolean darkFilter;
    public final int maxNativeZoom;
    public final String attributionText;
    public final String attributionUrl;

    private MapLayer(
            String id,
            String urlTemplate,
            boolean yxOrder,
            boolean darkFilter,
            int maxNativeZoom,
            String attributionText,
            String attributionUrl) {
        this.id = id;
        this.urlTemplate = urlTemplate;
        this.yxOrder = yxOrder;
        this.darkFilter = darkFilter;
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
        if ("esri".equals(id)) return ESRI_SATELLITE;
        if ("carto_dark".equals(id)) return OSM_DARK;
        if ("carto_light".equals(id)) return ESRI_LIGHT_GRAY;
        for (int i = 0; i < ALL.length; i++) {
            if (ALL[i].id.equals(id)) {
                return ALL[i];
            }
        }
        return OSM_STANDARD;
    }
}
