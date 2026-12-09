package com.melttape.api;

import com.melttape.core.scrapbook.AlbumSessionController;
import com.melttape.core.scrapbook.CanvasWidget;

/**
 * Extension point allowing addons to contribute custom actions to a widget's
 * right-click context menu.
 */
public interface WidgetContextActionContributor {
	String actionId();

	String labelTranslationKey();

	default int accentColor() {
		return 0;
	}

	boolean isAvailable(AlbumSessionController controller, int pageIndex, CanvasWidget widget);

	void execute(AlbumSessionController controller, int pageIndex, CanvasWidget widget);
}
