package com.melttape.api;

import com.melttape.core.scrapbook.AlbumSessionController;

/**
 * Extension point allowing addons to contribute custom actions to the scrapbook
 * page right-click context menu.
 */
public interface PageContextActionContributor {
	String actionId();

	String labelTranslationKey();

	default int accentColor() {
		return 0;
	}

	boolean isAvailable(AlbumSessionController controller, int pageIndex);

	void execute(AlbumSessionController controller, int pageIndex, double pageX, double pageY);
}
