package com.nativelongisland.onthissite;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class StartupLayerTest {
    private static final String POLYGONS = "{\"type\":\"FeatureCollection\",\"features\":["
        + "{\"type\":\"Feature\",\"properties\":{\"title\":\"Cove \\\"A\\\"\"},"
        + "\"geometry\":{\"type\":\"Polygon\",\"coordinates\":[[[-72.1234567,41],[-72,41],"
        + "[-72,40.9],[-72.1234567,41]]]}}]}";

    @Test public void passesTheOriginalCoordinatesToMapLibre() throws Exception {
        JSONObject layer = new JSONObject().put("geoJson", POLYGONS).put("count", 1);
        JSONObject received = new JSONObject(layer.toString());
        assertEquals(POLYGONS, NativeMapController.polygonText(received));
        assertEquals(1, NativeMapController.polygonCount(received));
        assertEquals(1, new JSONObject(POLYGONS).getJSONArray("features").length());
    }

    @Test public void readsPreviousAndBundledPages() throws Exception {
        JSONObject previous = new JSONObject(POLYGONS);
        assertEquals(previous.toString(), NativeMapController.polygonText(previous));
        assertEquals(1, NativeMapController.polygonCount(previous));
        assertEquals(0, NativeMapController.polygonCount(null));
        assertEquals(0, new JSONObject(NativeMapController.polygonText(null)).getJSONArray("features").length());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsIncompleteLayer() throws Exception {
        NativeMapController.polygonText(new JSONObject().put("geoJson", "{").put("count", 1));
    }
}
