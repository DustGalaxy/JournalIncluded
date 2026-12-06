package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MediaZoomCropTest {
	@Test
	void clampsZoomAndPanAndClearsIdentityProperties() {
		assertFalse(MediaZoomCrop.IDENTITY.isZoomed());
		assertEquals(MediaZoomCrop.IDENTITY, MediaZoomCrop.of(0.5, 0.2, 0.8));

		MediaZoomCrop clamped = MediaZoomCrop.of(9.0, -1.0, 2.5);
		assertEquals(MediaZoomCrop.MAX_ZOOM, clamped.zoom(), 1e-6);
		assertEquals(0.0, clamped.panX(), 1e-6);
		assertEquals(1.0, clamped.panY(), 1e-6);

		Map<String, String> props = new HashMap<>();
		clamped.writeToProperties(props);
		assertTrue(props.containsKey("zoom"));
		MediaZoomCrop loaded = MediaZoomCrop.fromProperties(props);
		assertEquals(MediaZoomCrop.MAX_ZOOM, loaded.zoom(), 1e-3);
		assertEquals(0.0, loaded.panX(), 1e-3);
		assertEquals(1.0, loaded.panY(), 1e-3);

		MediaZoomCrop.IDENTITY.writeToProperties(props);
		assertFalse(props.containsKey("zoom"));
		assertFalse(props.containsKey("panX"));
		assertFalse(props.containsKey("panY"));
	}

	@Test
	void zoomByPreservesAnchorPointAndPanByClampsToEdges() {
		// Zooming in toward bottom-right corner (anchor = 1.0, 1.0) keeps pan at 1.0, 1.0
		MediaZoomCrop zoomedCorner = MediaZoomCrop.IDENTITY.zoomBy(2.0, 1.0, 1.0);
		assertTrue(zoomedCorner.isZoomed());
		assertEquals(2.0, zoomedCorner.zoom(), 1e-6);
		assertEquals(1.0, zoomedCorner.panX(), 1e-6);
		assertEquals(1.0, zoomedCorner.panY(), 1e-6);

		// Dragging right (deltaNormX > 0) pans view toward left edge (panX decreases)
		MediaZoomCrop panned = zoomedCorner.panBy(0.5, 0.25);
		assertEquals(0.5, panned.panX(), 1e-6);
		assertEquals(0.75, panned.panY(), 1e-6);

		// UV region stays within [0, VIRTUAL_TEX_SIZE]
		MediaZoomCrop.UvRegion uv = panned.computeUvRegion();
		assertTrue(uv.u() >= 0.0f && uv.u() + uv.regionW() <= MediaZoomCrop.VIRTUAL_TEX_SIZE);
		assertTrue(uv.v() >= 0.0f && uv.v() + uv.regionH() <= MediaZoomCrop.VIRTUAL_TEX_SIZE);
	}
}
