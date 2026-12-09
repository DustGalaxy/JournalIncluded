package com.melttape.core.scrapbook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melttape.core.scrapbook.BookLayoutCalculator.Rect;
import org.junit.jupiter.api.Test;

class LightboxViewportTest {
	@Test
	void clampsZoomAndResetsPanAtOneX() {
		LightboxViewport vp = new LightboxViewport();
		assertFalse(vp.isZoomed());
		assertEquals(1.0, vp.zoom(), 1e-6);

		vp.zoomBy(20.0, 40.0, -20.0);
		assertEquals(LightboxViewport.MAX_ZOOM, vp.targetZoom(), 1e-6);
		assertTrue(vp.isZoomed());

		vp.zoomBy(0.05, 10.0, 10.0);
		assertEquals(LightboxViewport.MIN_ZOOM, vp.targetZoom(), 1e-6);
		assertEquals(0.0, vp.panX(), 1e-6);
		assertEquals(0.0, vp.panY(), 1e-6);
	}

	@Test
	void ticksSmoothlyAndClampsPanInsideViewportBounds() {
		LightboxViewport vp = new LightboxViewport();
		vp.setTargetZoom(2.0);
		for (int i = 0; i < 40; i++) {
			vp.tick(0.05, 400.0, 225.0, 500.0, 300.0);
		}
		assertEquals(2.0, vp.zoom(), 1e-3);

		vp.panBy(5000.0, -5000.0);
		vp.clampPan(400.0, 225.0, 500.0, 300.0);
		assertEquals(150.0, vp.panX(), 1e-6);
		assertEquals(-75.0, vp.panY(), 1e-6);

		vp.reset();
		assertFalse(vp.isZoomed());
		assertEquals(1.0, vp.zoom(), 1e-6);
	}

	@Test
	void computesAspectFittedAndScaledDrawRects() {
		Rect fitted = LightboxViewport.computeFittedRect(20, 30, 400, 300, 1600, 900);
		assertEquals(20, fitted.x());
		assertEquals(400, fitted.width());
		assertEquals(225, fitted.height());

		LightboxViewport vp = new LightboxViewport();
		vp.setTargetZoom(2.0);
		for (int i = 0; i < 40; i++) {
			vp.tick(0.05, fitted.width(), fitted.height(), 400, 300);
		}
		Rect zoomed = vp.computeDrawRect(20, 30, 400, 300, 1600, 900);
		assertEquals(800, zoomed.width());
		assertEquals(450, zoomed.height());
	}
}
